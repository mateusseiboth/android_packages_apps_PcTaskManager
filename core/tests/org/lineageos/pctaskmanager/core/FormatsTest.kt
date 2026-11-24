package org.lineageos.pctaskmanager.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatsTest {
    @Test
    fun `memory uses binary units with one decimal`() {
        assertEquals("512 KB", Formats.formatMemory(512))
        assertEquals("1.5 MB", Formats.formatMemory(1536))
        assertEquals("2.0 GB", Formats.formatMemory(2L * 1024 * 1024))
    }

    @Test
    fun `zero memory`() {
        assertEquals("0 KB", Formats.formatMemory(0))
    }

    @Test
    fun `cpu usage keeps two decimals`() {
        assertEquals("3.14 %", Formats.formatPercent(3.14159))
    }

    @Test
    fun `cpu time is hours, minutes and seconds`() {
        assertEquals("0:00:05", Formats.formatCpuTime(ticks = 500, ticksPerSecond = 100))
        assertEquals("1:02:03", Formats.formatCpuTime(ticks = 372_300, ticksPerSecond = 100))
    }
}
