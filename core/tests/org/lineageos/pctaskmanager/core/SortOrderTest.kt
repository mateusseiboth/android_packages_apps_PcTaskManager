package org.lineageos.pctaskmanager.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SortOrderTest {
    private val rows = listOf(
        ProcessRow(1, "beta", cpuPercent = 5.0, memoryKb = 300, cpuTicks = 10),
        ProcessRow(2, "Alpha", cpuPercent = 50.0, memoryKb = 100, cpuTicks = 30),
        ProcessRow(3, "gamma", cpuPercent = 1.0, memoryKb = 200, cpuTicks = 20),
    )

    @Test
    fun `starts with the busiest cpu first`() {
        assertEquals(listOf(2, 1, 3), SortOrder.DEFAULT.sort(rows).map { it.pid })
    }

    @Test
    fun `clicking the same column flips the direction`() {
        val order = SortOrder.DEFAULT.onHeaderClick(SortField.CPU)

        assertEquals(SortDirection.ASCENDING, order.direction)
        assertEquals(listOf(3, 1, 2), order.sort(rows).map { it.pid })
    }

    @Test
    fun `a number column starts descending and the name column ascending`() {
        assertEquals(SortOrder(SortField.MEMORY, SortDirection.DESCENDING), SortOrder.DEFAULT.onHeaderClick(SortField.MEMORY))
        assertEquals(SortOrder(SortField.NAME, SortDirection.ASCENDING), SortOrder.DEFAULT.onHeaderClick(SortField.NAME))
    }

    @Test
    fun `names sort ignoring case`() {
        val order = SortOrder(SortField.NAME, SortDirection.ASCENDING)

        assertEquals(listOf("Alpha", "beta", "gamma"), order.sort(rows).map { it.label })
    }

    @Test
    fun `sorts by cpu time and memory`() {
        assertEquals(listOf(2, 3, 1), SortOrder(SortField.CPU_TIME, SortDirection.DESCENDING).sort(rows).map { it.pid })
        assertEquals(listOf(2, 3, 1), SortOrder(SortField.MEMORY, SortDirection.ASCENDING).sort(rows).map { it.pid })
    }
}
