package org.lineageos.pctaskmanager.core

/** An app's use of the machine since the task manager opened (network: since boot, for the app's uid). */
data class AppUsage(
    val key: String,
    val label: String,
    val packageName: String?,
    val cpuTicks: Long,
    val networkBytes: Long,
    val isRunning: Boolean,
)

/** Adds up each app's CPU time between samples, so an app that ended keeps what it used. */
internal class AppUsageTracker {
    private val usage = LinkedHashMap<String, AppUsage>()
    private val networkBaseline = HashMap<Int, Long>()
    private var lastTicks = emptyMap<Int, Long>()
    private var isFirstSample = true

    fun onSample(apps: List<AppEntry>, uidNetBytes: Map<Int, Long>): List<AppUsage> {
        val installed = apps.filter { it.packageName != null }
        installed.forEach { app ->
            val before = usage[app.key]
            val added = app.processes.sumOf(::ticksAddedBy)
            usage[app.key] = AppUsage(
                app.key,
                app.label,
                app.packageName,
                (before?.cpuTicks ?: 0L) + added,
                networkSince(app, uidNetBytes) ?: before?.networkBytes ?: -1L,
                isRunning = true,
            )
        }
        val running = installed.map { it.key }.toSet()
        usage.keys.filter { it !in running }.forEach { key -> usage[key] = usage.getValue(key).copy(isRunning = false) }
        lastTicks = apps.flatMap { it.processes }.associate { it.pid to it.cpuTicks }
        isFirstSample = false
        return usage.values.toList()
    }

    /** The first sample is the baseline; a process seen later has run only since it started. */
    private fun ticksAddedBy(process: ProcessRow): Long {
        if (isFirstSample) return 0L
        val previous = lastTicks[process.pid] ?: return process.cpuTicks
        return (process.cpuTicks - previous).coerceAtLeast(0)
    }

    private fun networkSince(app: AppEntry, uidNetBytes: Map<Int, Long>): Long? {
        val uid = app.processes.firstOrNull()?.uid ?: return null
        val now = uidNetBytes[uid] ?: return null
        return now - networkBaseline.getOrPut(uid) { now }
    }
}

/** A user of the device and what runs under it. */
data class UserEntry(val userId: Int, val apps: List<AppEntry>) {
    val processCount get() = apps.sumOf { it.processes.size }
    val memoryKb get() = apps.sumOf { it.memoryKb }
    val cpuPercent get() = apps.sumOf { it.cpuPercent }
}

object UserGroups {
    const val UIDS_PER_USER = 100_000

    fun userIdOf(uid: Int): Int = (uid / UIDS_PER_USER).coerceAtLeast(0)

    /** The apps split by the user their processes run as, the user with the most memory first. */
    fun build(apps: List<AppEntry>): List<UserEntry> = apps
        .flatMap { app -> app.processes.map { process -> app to process } }
        .groupBy({ (_, process) -> userIdOf(process.uid) }, { it })
        .map { (userId, pairs) ->
            val perApp = pairs.groupBy({ it.first }, { it.second }).map { (app, processes) -> app.copy(processes = processes) }
            UserEntry(userId, perApp.sortedByDescending { it.memoryKb })
        }
        .sortedBy { it.userId }
}

/** The name Android shows for a uid: a well-known system name or the `u<user>_a<app>` form. */
object UidNames {
    private const val FIRST_APP_UID = 10_000
    private val SYSTEM_NAMES = mapOf(
        0 to "root", 1000 to "system", 1001 to "radio", 1002 to "bluetooth", 1013 to "media", 1017 to "keystore",
        1019 to "drm", 1027 to "nfc", 1041 to "audioserver", 1047 to "cameraserver", 1053 to "webview_zygote", 2000 to "shell",
    )

    fun format(uid: Int): String {
        val user = UserGroups.userIdOf(uid)
        val appId = uid % UserGroups.UIDS_PER_USER
        if (appId >= FIRST_APP_UID) return "u${user}_a${appId - FIRST_APP_UID}"
        return SYSTEM_NAMES[appId] ?: "u${user}_s$appId"
    }
}

/** An app that has a receiver for the boot broadcast, so it starts with the PC. */
data class StartupApp(
    val packageName: String,
    val label: String,
    val receivers: List<String>,
    val isEnabled: Boolean,
    val isSystem: Boolean,
)

/** A running service from `dumpsys activity services`. */
data class ServiceEntry(
    val userId: Int,
    val component: String,
    val processName: String,
    val pid: Int,
    val isForeground: Boolean,
    val runningMillis: Long,
) {
    val packageName get() = component.substringBefore('/')
    val className get() = component.substringAfter('/').let { if (it.startsWith(".")) packageName + it else it }
    val shortName get() = className.substringAfterLast('.')
}

object ServiceParser {
    private val RECORD = Regex("""\*\s+ServiceRecord\{\S+ u(\d+) (\S+?)(?: c:\S+)?\}""")
    private val APP = Regex("""^\s*app=ProcessRecord\{\S+ (\d+):(\S+?)/\S+\}""")
    private val FOREGROUND = Regex("""isForeground=(true|false)""")
    private val CREATED = Regex("""createTime=(\S+)""")

    /** Only the services that have a process now; a record with `app=null` is bound but not running. */
    fun parse(dump: String): List<ServiceEntry> {
        val entries = mutableListOf<ServiceEntry>()
        var current: Pending? = null
        dump.lineSequence().forEach { line ->
            val record = RECORD.find(line)
            if (record != null) {
                current?.toEntry()?.let(entries::add)
                current = Pending(record.groupValues[1].toInt(), record.groupValues[2])
                return@forEach
            }
            current?.read(line)
        }
        current?.toEntry()?.let(entries::add)
        return entries
    }

    private class Pending(val userId: Int, val component: String) {
        var pid: Int? = null
        var processName = ""
        var isForeground = false
        var runningMillis = 0L

        fun read(line: String) {
            APP.find(line)?.let {
                pid = it.groupValues[1].toIntOrNull()
                processName = it.groupValues[2]
            }
            FOREGROUND.find(line)?.let { isForeground = it.groupValues[1] == "true" }
            CREATED.find(line)?.let { runningMillis = WakelockParser.parseDuration(it.groupValues[1]) }
        }

        fun toEntry(): ServiceEntry? = pid?.let { ServiceEntry(userId, component, processName, it, isForeground, runningMillis) }
    }
}

/** The columns of the Details page. */
enum class DetailField(val isFirstAscending: Boolean, val comparator: Comparator<ProcessRow>) {
    PID(true, compareBy { it.pid }),
    NAME(true, compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }),
    USER(true, compareBy { it.uid }),
    STATE(true, compareBy { it.state }),
    CPU(false, compareBy { it.cpuPercent }),
    MEMORY(false, compareBy { it.memoryKb }),
    THREADS(false, compareBy { it.threads }),
}

data class DetailsOrder(val field: DetailField = DetailField.PID, val isAscending: Boolean = true) {
    fun sort(rows: List<ProcessRow>): List<ProcessRow> =
        rows.sortedWith(field.comparator.let { if (isAscending) it else it.reversed() })

    /** The same column flips the direction; another column starts in its natural direction. */
    fun onHeaderClick(clicked: DetailField): DetailsOrder {
        if (clicked != field) return DetailsOrder(clicked, clicked.isFirstAscending)
        return copy(isAscending = !isAscending)
    }
}
