package org.lineageos.pctaskmanager.core

/** Installed apps by package name. On the device it asks the package manager. */
fun interface AppCatalog {
    /** The app's label, or null when no app has this package name. */
    fun findLabel(packageName: String): String?
}

data class TaskManagerState(
    val cpuUsage: CpuUsage,
    val cpuHistory: List<CpuUsage>,
    val memory: MemoryBar,
    val swap: MemoryBar,
    val apps: List<AppEntry>,
    val performance: PerformanceState,
    val appHistory: List<AppUsage>,
) {
    val users get() = UserGroups.build(apps)

    fun findApp(key: String): AppEntry? = apps.firstOrNull { it.key == key }
}

/**
 * Turns successive samples into what the screen shows: machine CPU usage and its history, memory
 * bars and the apps with their processes. CPU usage needs two samples, so the first one shows zero.
 */
class TaskManagerEngine(private val catalog: AppCatalog, private val historySize: Int = 60) {
    private var previous: SystemSample? = null
    private var history = emptyList<CpuUsage>()
    private val performance = PerformanceTracker(historySize)
    private val appUsage = AppUsageTracker()

    fun onSample(sample: SystemSample): TaskManagerState {
        val before = previous
        previous = sample
        val usage = before?.let { CpuUsage.between(it.cpu, sample.cpu) } ?: CpuUsage.ZERO
        history = (history + usage).takeLast(historySize)
        val memory = sample.memInfo.memory()
        val apps = groupApps(buildRows(before, sample), buildNetworkRates(before, sample))
        return TaskManagerState(
            cpuUsage = usage,
            cpuHistory = history,
            memory = memory,
            swap = sample.memInfo.swap(),
            apps = apps,
            performance = performance.onSample(before, sample, 100.0 * memory.usedFraction),
            appHistory = appUsage.onSample(apps, sample.uidNetBytes),
        )
    }

    private fun buildRows(before: SystemSample?, sample: SystemSample): List<Pair<ProcessInfo, ProcessRow>> {
        val elapsedTicks = before?.let { sample.cpu.totalTicks - it.cpu.totalTicks } ?: 0L
        val seconds = before?.let { (sample.timeMillis - it.timeMillis) / 1000.0 } ?: 0.0
        val previous = before?.processes?.associateBy { it.pid }.orEmpty()
        return sample.processes
            .filterNot(::isKernelThread)
            .map { it to buildRow(it, previous[it.pid], elapsedTicks, seconds) }
    }

    private fun buildRow(process: ProcessInfo, before: ProcessInfo?, elapsedTicks: Long, seconds: Double) = ProcessRow(
        pid = process.pid,
        name = process.name,
        cpuPercent = cpuPercentOf(process, before?.cpuTicks, elapsedTicks),
        memoryKb = process.residentKb,
        cpuTicks = process.cpuTicks,
        uid = process.uid,
        state = process.state,
        threads = process.threads,
        diskBytesPerSecond = diskRateOf(process, before, seconds),
    )

    private fun diskRateOf(process: ProcessInfo, before: ProcessInfo?, seconds: Double): Long {
        if (process.ioBytes < 0 || before == null || before.ioBytes < 0 || seconds <= 0) return -1L
        return ((process.ioBytes - before.ioBytes).coerceAtLeast(0) / seconds).toLong()
    }

    /** Bytes per second by uid, from the counters of two samples; a uid without a counter has no entry. */
    private fun buildNetworkRates(before: SystemSample?, sample: SystemSample): Map<Int, Long> {
        val seconds = before?.let { (sample.timeMillis - it.timeMillis) / 1000.0 }?.takeIf { it > 0 } ?: return emptyMap()
        return sample.uidNetBytes.mapNotNull { (uid, bytes) ->
            before.uidNetBytes[uid]?.let { uid to ((bytes - it).coerceAtLeast(0) / seconds).toLong() }
        }.toMap()
    }

    private fun cpuPercentOf(process: ProcessInfo, previousTicks: Long?, elapsedTicks: Long): Double {
        if (previousTicks == null || elapsedTicks <= 0) return 0.0
        return 100.0 * (process.cpuTicks - previousTicks).coerceAtLeast(0) / elapsedTicks
    }

    private fun groupApps(rows: List<Pair<ProcessInfo, ProcessRow>>, networkRates: Map<Int, Long>): List<AppEntry> = rows
        .groupBy({ (process, _) -> identify(process) }, { (_, row) -> row })
        .map { (identity, processes) ->
            AppEntry(identity.key, identity.label, identity.packageName, processes, networkRates[processes.first().uid] ?: -1L)
        }

    /** Android names app processes "package" or "package:suffix"; anything else stands alone. */
    private fun identify(process: ProcessInfo): Identity {
        val packageName = process.name.substringBefore(':')
        val label = catalog.findLabel(packageName) ?: return Identity("pid:${process.pid}", process.name, null)
        return Identity(packageName, label, packageName)
    }

    /** Kernel threads own no user memory. */
    private fun isKernelThread(process: ProcessInfo) = process.residentKb == 0L

    private data class Identity(val key: String, val label: String, val packageName: String?)
}
