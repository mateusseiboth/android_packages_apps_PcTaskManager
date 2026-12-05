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

    /** Bytes per second, or a dash when the system does not tell (negative). */
    fun formatRate(bytesPerSecond: Double): String {
        if (bytesPerSecond < 0) return "-"
        return formatMemory((bytesPerSecond / 1024).toLong()) + "/s"
    }

    fun formatBytes(bytes: Long): String = if (bytes < 0) "-" else formatMemory(bytes / 1024)

    /** A clock speed: "3.20 GHz" or "800 MHz". */
    fun formatSpeed(mhz: Double): String {
        if (mhz >= 1000) return String.format(locale, "%.2f GHz", mhz / 1000)
        return String.format(locale, "%.0f MHz", mhz)
    }

    /** Time since boot as days:hh:mm:ss. */
    fun formatUptime(seconds: Long): String =
        String.format(locale, "%d:%02d:%02d:%02d", seconds / 86_400, seconds / 3600 % 24, seconds / 60 % 60, seconds % 60)

    private companion object {
        val UNITS = listOf("KB", "MB", "GB", "TB")
        const val STEP = 1024.0
    }
}
