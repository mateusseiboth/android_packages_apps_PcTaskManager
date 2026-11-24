package org.lineageos.pctaskmanager.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CpuTimesTest {
    private val stat = """
        cpu  1000 50 400 8000 100 20 30 0 0 0
        cpu0 500 25 200 4000 50 10 15 0 0 0
        intr 12345
    """.trimIndent()

    @Test
    fun `parses the aggregate cpu line`() {
        val times = CpuTimes.parse(stat)!!

        assertEquals(1050L, times.userTicks)
        assertEquals(450L, times.systemTicks)
        assertEquals(9600L, times.totalTicks)
    }

    @Test
    fun `missing cpu line gives null`() {
        assertNull(CpuTimes.parse("intr 1 2 3"))
    }

    @Test
    fun `usage is the share of user and system ticks between two samples`() {
        val before = CpuTimes(user = 100, system = 50, idle = 850)
        val after = CpuTimes(user = 130, system = 60, idle = 910)

        val usage = CpuUsage.between(before, after)

        assertEquals(30.0, usage.userPercent, 0.001)
        assertEquals(10.0, usage.systemPercent, 0.001)
        assertEquals(40.0, usage.totalPercent, 0.001)
    }

    @Test
    fun `no elapsed ticks gives zero usage`() {
        val same = CpuTimes(user = 1, system = 1, idle = 1)

        assertEquals(CpuUsage.ZERO, CpuUsage.between(same, same))
    }
}
