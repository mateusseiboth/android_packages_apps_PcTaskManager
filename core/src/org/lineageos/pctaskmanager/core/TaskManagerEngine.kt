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
) {
    fun findApp(key: String): AppEntry? = apps.firstOrNull { it.key == key }
}

/**
 * Turns successive samples into what the screen shows: machine CPU usage and its history, memory
 * bars and the apps with their processes. CPU usage needs two samples, so the first one shows zero.
 */
class TaskManagerEngine(private val catalog: AppCatalog, private val historySize: Int = 60) {
    private var previous: SystemSample? = null
    private var history = emptyList<CpuUsage>()

    fun onSample(sample: SystemSample): TaskManagerState {
        val before = previous
        previous = sample
        val usage = before?.let { CpuUsage.between(it.cpu, sample.cpu) } ?: CpuUsage.ZERO
        history = (history + usage).takeLast(historySize)
        return TaskManagerState(
            cpuUsage = usage,
            cpuHistory = history,
            memory = sample.memInfo.memory(),
            swap = sample.memInfo.swap(),
            apps = groupApps(buildRows(before, sample)),
        )
    }

    private fun buildRows(before: SystemSample?, sample: SystemSample): List<Pair<ProcessInfo, ProcessRow>> {
        val elapsedTicks = before?.let { sample.cpu.totalTicks - it.cpu.totalTicks } ?: 0L
        val previousTicks = before?.processes?.associate { it.pid to it.cpuTicks }.orEmpty()
        return sample.processes
            .filterNot(::isKernelThread)
            .map { it to ProcessRow(it.pid, it.name, cpuPercentOf(it, previousTicks[it.pid], elapsedTicks), it.residentKb, it.cpuTicks) }
    }

    private fun cpuPercentOf(process: ProcessInfo, previousTicks: Long?, elapsedTicks: Long): Double {
        if (previousTicks == null || elapsedTicks <= 0) return 0.0
        return 100.0 * (process.cpuTicks - previousTicks).coerceAtLeast(0) / elapsedTicks
    }

    private fun groupApps(rows: List<Pair<ProcessInfo, ProcessRow>>): List<AppEntry> = rows
        .groupBy({ (process, _) -> identify(process) }, { (_, row) -> row })
        .map { (identity, processes) -> AppEntry(identity.key, identity.label, identity.packageName, processes) }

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
