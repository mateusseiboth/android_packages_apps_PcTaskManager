package org.lineageos.pctaskmanager.core

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatsTest {
    private val english = Formats(Locale.US)
    private val portuguese = Formats(Locale.forLanguageTag("pt-BR"))

    @Test
    fun `memory uses binary units with one decimal`() {
        assertEquals("512 KB", english.formatMemory(512))
        assertEquals("1.5 MB", english.formatMemory(1536))
        assertEquals("2.0 GB", english.formatMemory(2L * 1024 * 1024))
    }

    @Test
    fun `zero memory`() {
        assertEquals("0 KB", english.formatMemory(0))
    }

    @Test
    fun `cpu usage keeps two decimals`() {
        assertEquals("3.14 %", english.formatPercent(3.14159))
    }

    @Test
    fun `cpu time is hours, minutes and seconds`() {
        assertEquals("0:00:05", english.formatCpuTime(ticks = 500, ticksPerSecond = 100))
        assertEquals("1:02:03", english.formatCpuTime(ticks = 372_300, ticksPerSecond = 100))
    }

    @Test
    fun `decimals follow the user's language`() {
        assertEquals("3,14 %", portuguese.formatPercent(3.14159))
        assertEquals("1,5 MB", portuguese.formatMemory(1536))
    }

    @Test
    fun `cpu time reads the same in every language`() {
        assertEquals("1:02:03", portuguese.formatCpuTime(ticks = 372_300, ticksPerSecond = 100))
    }
}
