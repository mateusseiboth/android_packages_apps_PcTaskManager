package org.lineageos.pctaskmanager.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ChartScaleTest {
    @Test
    fun `the newest value sits on the right edge and older ones scroll left`() {
        val points = ChartScale(capacity = 5, maxValue = 100.0).buildPoints(listOf(0.0, 50.0, 100.0))

        assertEquals(listOf(ChartPoint(0.5f, 1f), ChartPoint(0.75f, 0.5f), ChartPoint(1f, 0f)), points)
    }

    @Test
    fun `values above the maximum are clamped to the top`() {
        val points = ChartScale(capacity = 2, maxValue = 100.0).buildPoints(listOf(150.0))

        assertEquals(listOf(ChartPoint(1f, 0f)), points)
    }

    @Test
    fun `only the last capacity values are drawn`() {
        val points = ChartScale(capacity = 2, maxValue = 10.0).buildPoints(listOf(1.0, 2.0, 3.0))

        assertEquals(2, points.size)
        assertEquals(0f, points.first().x)
    }
}
