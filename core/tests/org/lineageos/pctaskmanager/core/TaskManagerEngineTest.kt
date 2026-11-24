package org.lineageos.pctaskmanager.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskManagerEngineTest {
    private val catalog = object : AppCatalog {
        private val labels = mapOf("com.example.browser" to "Browser", "com.example.notes" to "Notes")
        override fun findLabel(packageName: String) = labels[packageName]
    }
    private val memInfo = MemInfo(1000, 100, 50, 250, 0, 0)

    private fun process(pid: Int, name: String, ticks: Long, kb: Long = 100) = ProcessInfo(pid, 10_000 + pid, name, ticks, kb)

    private fun sample(time: Long, totalTicks: Long, vararg processes: ProcessInfo) =
        SystemSample(time, CpuTimes(user = totalTicks / 2, system = totalTicks / 4, idle = totalTicks / 4), memInfo, processes.toList())

    @Test
    fun `groups the processes of one package into one app`() {
        val state = TaskManagerEngine(catalog).onSample(
            sample(0, 1000, process(1, "com.example.browser", 10), process(2, "com.example.browser:tab", 20)),
        )

        val browser = state.apps.single()
        assertEquals("com.example.browser", browser.key)
        assertEquals("Browser", browser.label)
        assertEquals("com.example.browser", browser.packageName)
        assertEquals(listOf(1, 2), browser.processes.map { it.pid })
        assertEquals(200L, browser.memoryKb)
        assertEquals(30L, browser.cpuTicks)
    }

    @Test
    fun `a process that is not an app is listed on its own`() {
        val state = TaskManagerEngine(catalog).onSample(sample(0, 1000, process(7, "surfaceflinger", 5)))

        val native = state.apps.single()
        assertEquals("pid:7", native.key)
        assertEquals("surfaceflinger", native.label)
        assertNull(native.packageName)
    }

    @Test
    fun `kernel threads are left out`() {
        val state = TaskManagerEngine(catalog).onSample(sample(0, 1000, process(3, "kworker/0:1", 5, kb = 0)))

        assertEquals(emptyList<AppEntry>(), state.apps)
    }

    @Test
    fun `cpu usage of an app is its share of the machine since the previous sample`() {
        val engine = TaskManagerEngine(catalog)
        engine.onSample(sample(0, 1000, process(1, "com.example.browser", 10), process(2, "com.example.browser:tab", 20)))

        val state = engine.onSample(sample(1000, 1200, process(1, "com.example.browser", 30), process(2, "com.example.browser:tab", 40)))

        assertEquals(20.0, state.apps.single().cpuPercent, 0.001)
        assertEquals(listOf(10.0, 10.0), state.apps.single().processes.map { it.cpuPercent })
    }

    @Test
    fun `a process seen for the first time has no usage yet`() {
        val engine = TaskManagerEngine(catalog)
        engine.onSample(sample(0, 1000))

        val state = engine.onSample(sample(1000, 1200, process(9, "com.example.notes", 500)))

        assertEquals(0.0, state.apps.single().cpuPercent, 0.0)
    }

    @Test
    fun `keeps a bounded history of the machine cpu usage`() {
        val engine = TaskManagerEngine(catalog, historySize = 2)
        listOf(0L, 100L, 200L, 300L).forEach { engine.onSample(sample(it, 1000 + it * 4)) }

        val state = engine.onSample(sample(400, 2600))

        assertEquals(2, state.cpuHistory.size)
        assertEquals(state.cpuUsage, state.cpuHistory.last())
        assertEquals(75.0, state.cpuUsage.totalPercent, 0.001)
    }

    @Test
    fun `memory and swap bars come from meminfo`() {
        val state = TaskManagerEngine(catalog).onSample(sample(0, 1000))

        assertEquals(memInfo.memory(), state.memory)
        assertEquals(memInfo.swap(), state.swap)
    }

    @Test
    fun `finds an app by key`() {
        val state = TaskManagerEngine(catalog).onSample(sample(0, 1000, process(1, "com.example.notes", 1)))

        assertEquals("Notes", state.findApp("com.example.notes")?.label)
        assertNull(state.findApp("com.example.gone"))
    }
}
