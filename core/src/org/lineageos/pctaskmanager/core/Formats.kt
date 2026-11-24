package org.lineageos.pctaskmanager.core

import java.util.Locale
import kotlin.math.pow

/** Numbers as the table shows them. Units stay in English symbols (KB, MB, GB) in every language. */
object Formats {
    private val UNITS = listOf("KB", "MB", "GB", "TB")
    private const val STEP = 1024.0

    fun formatMemory(kb: Long): String {
        val exponent = (1..UNITS.lastIndex).lastOrNull { kb >= STEP.pow(it) } ?: 0
        if (exponent == 0) return "$kb ${UNITS[0]}"
        val value = kb / STEP.pow(exponent)
        return String.format(Locale.ROOT, "%.1f %s", value, UNITS[exponent])
    }

    fun formatPercent(percent: Double): String = String.format(Locale.ROOT, "%.2f %%", percent)

    fun formatCpuTime(ticks: Long, ticksPerSecond: Long): String {
        val seconds = ticks / ticksPerSecond.coerceAtLeast(1)
        return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    }
}
