package org.lineageos.pctaskmanager.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CpuModelTest {
    @Test
    fun `reads the model name and counts the threads`() {
        val cpuinfo = """
            processor	: 0
            model name	: AMD Ryzen 5 5600U with Radeon Graphics
            processor	: 1
            model name	: AMD Ryzen 5 5600U with Radeon Graphics
        """.trimIndent()

        assertEquals(CpuModel("AMD Ryzen 5 5600U with Radeon Graphics", 2), CpuModel.parse(cpuinfo))
    }

    @Test
    fun `squeezes repeated spaces in the model name`() {
        assertEquals("Intel(R) Core(TM) i5", CpuModel.parse("processor : 0\nmodel name : Intel(R)  Core(TM)   i5\n").name)
    }

    @Test
    fun `unknown model when the field is missing`() {
        assertEquals(CpuModel("", 1), CpuModel.parse("processor : 0\n"))
    }
}
