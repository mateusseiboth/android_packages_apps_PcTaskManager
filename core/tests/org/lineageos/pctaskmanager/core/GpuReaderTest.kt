package org.lineageos.pctaskmanager.core

import org.junit.Assert.assertEquals
import org.junit.Test

class GpuReaderTest {
    // A Ryzen integrated GPU on card0 and a Radeon card on card1 (#722). The render node points at the same PCI device.
    private val files = mapOf(
        "/sys/class/drm/card0/device/vendor" to "0x1002\n",
        "/sys/class/drm/card0/device/uevent" to "DRIVER=amdgpu\nPCI_SLOT_NAME=0000:7c:00.0\n",
        "/sys/class/drm/card0/device/gpu_busy_percent" to "3\n",
        "/sys/class/drm/card0/device/mem_info_vram_total" to "536870912\n",
        "/sys/class/drm/card0/device/hwmon/hwmon3/temp1_input" to "45000\n",
        "/sys/class/drm/card1/device/vendor" to "0x1002\n",
        "/sys/class/drm/card1/device/uevent" to "DRIVER=amdgpu\nPCI_SLOT_NAME=0000:03:00.0\n",
        "/sys/class/drm/card1/device/gpu_busy_percent" to "97\n",
        "/sys/class/drm/card1/device/mem_info_vram_total" to "17179869184\n",
        "/sys/class/drm/card1/device/hwmon/hwmon4/temp1_input" to "60000\n",
        "/sys/class/drm/renderD128/device/vendor" to "0x1002\n",
    )
    private val source = object : ProcSource {
        override fun read(path: String) = files[path]
        override fun listPids() = emptyList<Int>()
    }
    private val catalog = object : AppCatalog {
        override fun findLabel(packageName: String): String? = null
    }

    private fun sample(time: Long, vararg gpus: GpuReading) =
        SystemSample(time, CpuTimes(0, 0, 0), MemInfo(1000, 100, 50, 250, 0, 0), emptyList(), gpus = gpus.toList())

    @Test
    fun `every card with a vendor id is its own GPU`() {
        val gpus = GpuReader(source).read()

        assertEquals(listOf("card0", "card1"), gpus.map { it.card })
        assertEquals(listOf(3.0, 97.0), gpus.map { it.busyPercent })
        assertEquals(listOf(524_288L, 16_777_216L), gpus.map { it.vramTotalKb })
        assertEquals(listOf(45.0, 60.0), gpus.map { it.temperatureCelsius })
    }

    @Test
    fun `an Ivy Bridge GPU asleep in RC6p reads idle, not busy`() {
        // The hardware moves a sleeping Ivy Bridge GPU into RC6p, so rc6 stays flat while rc6p grows (#800). The legacy
        // power folder repeats the gt0 counters and must not count the idle time twice.
        val ivyBridge = mutableMapOf(
            "/sys/class/drm/card0/device/vendor" to "0x8086\n",
            "/sys/class/drm/card0/device/uevent" to "DRIVER=i915\n",
            "/sys/class/drm/card0/gt/gt0/rc6_enable" to "7\n",
        )
        val setRc6p = { rc6p: String ->
            listOf("gt/gt0", "power").forEach { folder ->
                ivyBridge["/sys/class/drm/card0/$folder/rc6_residency_ms"] = "100\n"
                ivyBridge["/sys/class/drm/card0/$folder/rc6p_residency_ms"] = rc6p
                ivyBridge["/sys/class/drm/card0/$folder/rc6pp_residency_ms"] = "0\n"
            }
        }
        val reader = GpuReader(object : ProcSource {
            override fun read(path: String) = ivyBridge[path]
            override fun listPids() = emptyList<Int>()
        })
        setRc6p("5000\n")
        reader.read(0L)
        setRc6p("5950\n")

        assertEquals(listOf(5.0), reader.read(1000L).map { it.busyPercent })
    }

    @Test
    fun `each GPU keeps its own load history`() {
        val engine = TaskManagerEngine(catalog)
        engine.onSample(sample(0, GpuReading("AMD GPU", 3.0, 0, 0, card = "card0"), GpuReading("AMD GPU", 97.0, 0, 0, card = "card1")))

        val state = engine.onSample(
            sample(1000, GpuReading("AMD GPU", 5.0, 0, 0, card = "card0"), GpuReading("AMD GPU", 90.0, 0, 0, card = "card1")),
        )

        assertEquals(listOf(listOf(3.0, 5.0), listOf(97.0, 90.0)), state.performance.gpus.map { it.busyHistory })
    }
}
