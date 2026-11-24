package org.lineageos.pctaskmanager.core

import org.junit.Assert.assertEquals
import org.junit.Test

class MemInfoTest {
    private val meminfo = """
        MemTotal:        8000000 kB
        MemFree:         1000000 kB
        MemAvailable:    5000000 kB
        Buffers:          500000 kB
        Cached:          2000000 kB
        SwapCached:            0 kB
        SReclaimable:     300000 kB
        SwapTotal:       4000000 kB
        SwapFree:        3000000 kB
    """.trimIndent()

    @Test
    fun `reads the fields in kilobytes`() {
        val info = MemInfo.parse(meminfo)

        assertEquals(8_000_000L, info.totalKb)
        assertEquals(1_000_000L, info.freeKb)
        assertEquals(500_000L, info.buffersKb)
        assertEquals(2_300_000L, info.cachedKb)
        assertEquals(4_000_000L, info.swapTotalKb)
        assertEquals(3_000_000L, info.swapFreeKb)
    }

    @Test
    fun `used memory leaves out free, buffers and cache`() {
        val memory = MemInfo.parse(meminfo).memory()

        assertEquals(4_200_000L, memory.usedKb)
        assertEquals(listOf(4_200_000L, 500_000L, 2_300_000L, 1_000_000L), memory.segmentsKb)
        assertEquals(0.525, memory.usedFraction, 0.0001)
    }

    @Test
    fun `swap is split into used and free`() {
        val swap = MemInfo.parse(meminfo).swap()

        assertEquals(listOf(1_000_000L, 3_000_000L), swap.segmentsKb)
        assertEquals(0.25, swap.usedFraction, 0.0001)
    }

    @Test
    fun `no swap gives an empty bar`() {
        val swap = MemInfo.parse("MemTotal: 10 kB").swap()

        assertEquals(0.0, swap.usedFraction, 0.0)
    }

    @Test
    fun `missing fields count as zero`() {
        assertEquals(0L, MemInfo.parse("").totalKb)
    }
}
