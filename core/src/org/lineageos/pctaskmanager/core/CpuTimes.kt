package org.lineageos.pctaskmanager.core

/** CPU time of the whole machine, in clock ticks, from the aggregate `cpu` line of /proc/stat. */
data class CpuTimes(val user: Long, val system: Long, val idle: Long) {
    val userTicks get() = user
    val systemTicks get() = system
    val totalTicks get() = user + system + idle

    companion object {
        // cpu user nice system idle iowait irq softirq steal ...
        private const val USER = 0
        private const val NICE = 1
        private const val SYSTEM = 2
        private const val IDLE = 3
        private const val IOWAIT = 4
        private const val IRQ = 5
        private const val SOFTIRQ = 6
        private const val STEAL = 7

        fun parse(stat: String): CpuTimes? {
            val line = stat.lineSequence().firstOrNull { it.startsWith("cpu ") } ?: return null
            val ticks = line.split(WHITESPACE).drop(1).map { it.toLongOrNull() ?: 0L }
            val at = { index: Int -> ticks.getOrElse(index) { 0L } }
            return CpuTimes(
                user = at(USER) + at(NICE),
                system = at(SYSTEM) + at(IRQ) + at(SOFTIRQ) + at(STEAL),
                idle = at(IDLE) + at(IOWAIT),
            )
        }
    }
}

/** Share of the machine's CPU time spent in user and system code between two samples. */
data class CpuUsage(val userPercent: Double, val systemPercent: Double) {
    val totalPercent get() = userPercent + systemPercent

    companion object {
        val ZERO = CpuUsage(0.0, 0.0)

        fun between(before: CpuTimes, after: CpuTimes): CpuUsage {
            val elapsed = after.totalTicks - before.totalTicks
            if (elapsed <= 0) return ZERO
            val percentOf = { ticks: Long -> 100.0 * ticks.coerceAtLeast(0) / elapsed }
            return CpuUsage(
                userPercent = percentOf(after.userTicks - before.userTicks),
                systemPercent = percentOf(after.systemTicks - before.systemTicks),
            )
        }
    }
}

internal val WHITESPACE = Regex("\\s+")
