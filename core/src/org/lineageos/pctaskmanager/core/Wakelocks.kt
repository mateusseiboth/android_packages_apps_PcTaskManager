package org.lineageos.pctaskmanager.core

/** Where a wakelock comes from: the framework's power manager or a kernel wakeup source. */
enum class WakelockSource { FRAMEWORK, KERNEL }

/** Something keeping the system awake right now; [uid] is -1 when the source does not say. */
data class Wakelock(val source: WakelockSource, val name: String, val uid: Int, val activeMillis: Long)

/** Parses what keeps the PC awake out of `dumpsys power` and the kernel's wakeup_sources. */
object WakelockParser {
    private val PARTIAL_LINE = Regex("""^\s*PARTIAL_WAKE_LOCK\s+'(.*)'(.*)$""")
    private val ACQUIRED = Regex("""ACQ=(\S+)""")
    private val UID = Regex("""uid=(\d+)""")
    private val DURATION_PART = Regex("""(\d+)(ms|d|h|m|s)""")
    private val UNIT_MILLIS = mapOf("ms" to 1L, "s" to 1_000L, "m" to 60_000L, "h" to 3_600_000L, "d" to 86_400_000L)

    /** The partial wakelocks (the ones that keep the CPU on) in the "Wake Locks" part of `dumpsys power`. */
    fun parseFramework(dump: String): List<Wakelock> = dump.lineSequence().mapNotNull { line ->
        val match = PARTIAL_LINE.find(line) ?: return@mapNotNull null
        val details = match.groupValues[2]
        Wakelock(
            source = WakelockSource.FRAMEWORK,
            name = match.groupValues[1],
            uid = UID.find(details)?.groupValues?.get(1)?.toIntOrNull() ?: -1,
            activeMillis = ACQUIRED.find(details)?.groupValues?.get(1)?.let(::parseDuration) ?: 0L,
        )
    }.toList()

    /** Android's duration text ("-1h2m3s4ms", the minus meaning "ago") in milliseconds. */
    fun parseDuration(text: String): Long =
        DURATION_PART.findAll(text).sumOf { it.groupValues[1].toLong() * UNIT_MILLIS.getValue(it.groupValues[2]) }

    /**
     * The kernel's wakeup_sources table: name, active_count, event_count, wakeup_count, expire_count,
     * active_since, total_time, max_time, last_change, prevent_sleep_time. Only sources active now
     * (active_since above zero, in milliseconds) are listed.
     */
    fun parseKernel(table: String): List<Wakelock> = table.lineSequence().drop(1).mapNotNull { line ->
        val columns = line.trim().split(Regex("""\s+"""))
        if (columns.size <= NUMBER_COLUMNS) return@mapNotNull null
        val activeSince = columns[columns.size - ACTIVE_SINCE_FROM_END].toLongOrNull()?.takeIf { it > 0 }
            ?: return@mapNotNull null
        // Source names may hold spaces: everything before the nine numbers is the name.
        Wakelock(WakelockSource.KERNEL, columns.dropLast(NUMBER_COLUMNS).joinToString(" "), -1, activeSince)
    }.toList()

    private const val NUMBER_COLUMNS = 9
    private const val ACTIVE_SINCE_FROM_END = 5
}
