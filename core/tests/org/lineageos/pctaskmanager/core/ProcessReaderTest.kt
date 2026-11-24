package org.lineageos.pctaskmanager.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProcessReaderTest {
    private val files = mutableMapOf(
        "/proc/stat" to "cpu  10 0 5 85 0 0 0 0 0 0\n",
        "/proc/meminfo" to "MemTotal: 100 kB\n",
        "/proc/412/stat" to "412 (system_server) S 1 412 0 0 -1 0 0 0 0 0 300 200 0 0 20 0 90 0 1500 0 0",
        "/proc/412/status" to "Name:\tsystem_server\nUid:\t1000\t1000\t1000\t1000\nVmRSS:\t  250000 kB\n",
        "/proc/412/cmdline" to "system_server\u0000",
        "/proc/900/stat" to "900 (Web Content (x)) R 1 900 0 0 -1 0 0 0 0 0 40 10 0 0 20 0 1 0 9000 0 0",
        "/proc/900/status" to "Name:\tWeb Content\nUid:\t10071\t10071\t10071\t10071\nVmRSS:\t  1000 kB\n",
        "/proc/900/cmdline" to "com.example.browser:tab\u0000--type=renderer\u0000",
        "/proc/77/stat" to "77 (kworker/0:1) I 2 0 0 0 -1 0 0 0 0 0 0 3 0 0 20 0 1 0 20 0 0",
        "/proc/77/status" to "Name:\tkworker/0:1\nUid:\t0\t0\t0\t0\n",
        "/proc/77/cmdline" to "",
        "/proc/300/stat" to "300 (surfaceflinger) S 1 300 0 0 -1 0 0 0 0 0 7 3 0 0 20 0 1 0 20 0 0",
        "/proc/300/status" to "Uid:\t1000\t1000\t1000\t1000\nVmRSS:\t  9000 kB\n",
        "/proc/300/cmdline" to "/system/bin/surfaceflinger\u0000",
    )
    private val source = object : ProcSource {
        override fun read(path: String) = files[path]
        override fun listPids() = listOf(412, 900, 77, 5, 300)
    }

    @Test
    fun `reads name, uid, cpu ticks and resident memory of each process`() {
        val processes = ProcessReader(source).readProcesses().associateBy { it.pid }

        val server = processes.getValue(412)
        assertEquals("system_server", server.name)
        assertEquals(1000, server.uid)
        assertEquals(500L, server.cpuTicks)
        assertEquals(250_000L, server.residentKb)
    }

    @Test
    fun `the command line wins over the short kernel name`() {
        val tab = ProcessReader(source).readProcesses().single { it.pid == 900 }

        assertEquals("com.example.browser:tab", tab.name)
        assertEquals(50L, tab.cpuTicks)
    }

    @Test
    fun `programs started from a path show only the program name`() {
        val flinger = ProcessReader(source).readProcesses().single { it.pid == 300 }

        assertEquals("surfaceflinger", flinger.name)
    }

    @Test
    fun `kernel threads keep the kernel name and have no memory`() {
        val worker = ProcessReader(source).readProcesses().single { it.pid == 77 }

        assertEquals("kworker/0:1", worker.name)
        assertEquals(0L, worker.residentKb)
    }

    @Test
    fun `a process that ended between listing and reading is skipped`() {
        val pids = ProcessReader(source).readProcesses().map { it.pid }

        assertEquals(listOf(412, 900, 77, 300), pids)
    }

    @Test
    fun `parses a stat line whose name has spaces and parentheses`() {
        val stat = ProcStat.parse("900 (Web Content (x)) R 1 900 0 0 -1 0 0 0 0 0 40 10 0 0 20 0 1 0 9000 0 0")!!

        assertEquals("Web Content (x)", stat.comm)
        assertEquals(50L, stat.cpuTicks)
    }

    @Test
    fun `a truncated stat line gives null`() {
        assertNull(ProcStat.parse("12 (x) S 1"))
    }

    @Test
    fun `samples the whole system at once`() {
        val sample = ProcessReader(source).readSample(nowMillis = 42)

        assertEquals(42L, sample.timeMillis)
        assertEquals(100L, sample.cpu.totalTicks)
        assertEquals(100L, sample.memInfo.totalKb)
        assertEquals(4, sample.processes.size)
    }
}
