package org.lineageos.pctaskmanager.core

import java.util.Locale
import kotlin.math.pow

/**
 * Numbers as the table shows them, in the user's [locale] ("3,14 %" in Portuguese). Units stay in
 * English symbols (KB, MB, GB) in every language.
 */
class Formats(private val locale: Locale) {
    fun formatMemory(kb: Long): String {
        val exponent = (1..UNITS.lastIndex).lastOrNull { kb >= STEP.pow(it) } ?: 0
        if (exponent == 0) return String.format(locale, "%d %s", kb, UNITS[0])
        val value = kb / STEP.pow(exponent)
        return String.format(locale, "%.1f %s", value, UNITS[exponent])
    }

    fun formatPercent(percent: Double): String = String.format(locale, "%.2f %%", percent)

    fun formatCpuTime(ticks: Long, ticksPerSecond: Long): String {
        val seconds = ticks / ticksPerSecond.coerceAtLeast(1)
        return String.format(locale, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    }

    /** How long something has been active, as h:mm:ss. */
    fun formatActiveTime(millis: Long): String = formatCpuTime(millis / 1000, 1)

    private companion object {
        val UNITS = listOf("KB", "MB", "GB", "TB")
        const val STEP = 1024.0
    }
}
