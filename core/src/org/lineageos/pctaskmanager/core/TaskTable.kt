package org.lineageos.pctaskmanager.core

/** What every table row shows, for an app and for one of its processes alike. */
interface TableRow {
    val label: String
    val cpuPercent: Double
    val memoryKb: Long
    val cpuTicks: Long
}

data class ProcessRow(
    val pid: Int,
    val name: String,
    override val cpuPercent: Double,
    override val memoryKb: Long,
    override val cpuTicks: Long,
) : TableRow {
    override val label get() = name
}

/** An installed app with all its processes, or a single process that belongs to no app. */
data class AppEntry(
    val key: String,
    override val label: String,
    val packageName: String?,
    val processes: List<ProcessRow>,
) : TableRow {
    override val cpuPercent get() = processes.sumOf { it.cpuPercent }
    override val memoryKb get() = processes.sumOf { it.memoryKb }
    override val cpuTicks get() = processes.sumOf { it.cpuTicks }
}

enum class SortField(val firstDirection: SortDirection, val comparator: Comparator<TableRow>) {
    NAME(SortDirection.ASCENDING, compareBy(String.CASE_INSENSITIVE_ORDER) { it.label }),
    CPU(SortDirection.DESCENDING, compareBy { it.cpuPercent }),
    MEMORY(SortDirection.DESCENDING, compareBy { it.memoryKb }),
    CPU_TIME(SortDirection.DESCENDING, compareBy { it.cpuTicks }),
}

enum class SortDirection(val orient: (Comparator<TableRow>) -> Comparator<TableRow>) {
    ASCENDING({ it }),
    DESCENDING({ it.reversed() }),
}

data class SortOrder(val field: SortField, val direction: SortDirection) {
    fun <T : TableRow> sort(rows: List<T>): List<T> = rows.sortedWith(direction.orient(field.comparator))

    /** The same column flips the direction; another column starts in its natural direction. */
    fun onHeaderClick(clicked: SortField): SortOrder {
        if (clicked != field) return SortOrder(clicked, clicked.firstDirection)
        return copy(direction = SortDirection.entries.first { it != direction })
    }

    companion object {
        val DEFAULT = SortOrder(SortField.CPU, SortDirection.DESCENDING)
    }
}

/** Apps the user may end: the ones with a package, except those the system needs running. */
class EndTaskPolicy(private val protectedPackages: Set<String>) {
    fun isEndable(app: AppEntry): Boolean {
        val packageName = app.packageName ?: return false
        return packageName !in protectedPackages
    }
}
