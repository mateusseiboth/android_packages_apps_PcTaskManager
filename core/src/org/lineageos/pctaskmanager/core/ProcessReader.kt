package org.lineageos.pctaskmanager.core

/** Where /proc is read from: the real file system on the device, a map in the tests. */
interface ProcSource {
    /** The file's text, or null when it cannot be read (the process ended, no permission). */
    fun read(path: String): String?

    fun listPids(): List<Int>
}

/** One process at one moment. */
data class ProcessInfo(
    val pid: Int,
    val uid: Int,
    val name: String,
    val cpuTicks: Long,
    val residentKb: Long,
    val state: Char = '?',
    val threads: Int = 0,
    /** Bytes the process read from and wrote to disk since it started; -1 when /proc/<pid>/io is not readable. */
    val ioBytes: Long = -1L,
)

/** Everything one refresh needs, read together so the numbers belong to the same moment. */
data class SystemSample(
    val timeMillis: Long,
    val cpu: CpuTimes,
    val memInfo: MemInfo,
    val processes: List<ProcessInfo>,
    val uptimeSeconds: Double = 0.0,
    val cpuMhz: List<Double> = emptyList(),
    val disks: List<DiskCounters> = emptyList(),
    val networks: List<NetCounters> = emptyList(),
    val gpus: List<GpuReading> = emptyList(),
    /** Bytes sent and received since boot, by uid; a uid the system does not count is missing. */
    val uidNetBytes: Map<Int, Long> = emptyMap(),
)

/** The fields of /proc/<pid>/stat the task manager uses. */
data class ProcStat(val comm: String, val cpuTicks: Long, val state: Char = '?', val threads: Int = 0) {
    companion object {
        // Fields after the ")" that closes the name: state is 0, utime is 11 and stime is 12.
        private const val UTIME = 11
        private const val STIME = 12
        private const val THREADS = 17

        fun parse(stat: String): ProcStat? {
            val open = stat.indexOf('(')
            val close = stat.lastIndexOf(')')
            if (open < 0 || close < open) return null
            val fields = stat.substring(close + 1).trim().split(WHITESPACE)
            if (fields.size <= STIME) return null
            val ticks = fields[UTIME].toLongOrNull() ?: return null
            val systemTicks = fields[STIME].toLongOrNull() ?: return null
            return ProcStat(
                stat.substring(open + 1, close),
                ticks + systemTicks,
                fields[0].firstOrNull() ?: '?',
                fields.getOrNull(THREADS)?.toIntOrNull() ?: 0,
            )
        }
    }
}

/** [uidBytes] gives the bytes a uid sent and received since boot, or null when the system does not count them. */
class ProcessReader(private val source: ProcSource, private val uidBytes: (Int) -> Long? = { null }) {
    private val gpuReader = GpuReader(source)

    fun readSample(nowMillis: Long): SystemSample {
        val processes = readProcesses()
        return SystemSample(
            timeMillis = nowMillis,
            cpu = source.read("/proc/stat")?.let(CpuTimes::parse) ?: CpuTimes(0, 0, 0),
            memInfo = MemInfo.parse(source.read("/proc/meminfo").orEmpty()),
            processes = processes,
            uptimeSeconds = source.read("/proc/uptime")?.trim()?.substringBefore(' ')?.toDoubleOrNull() ?: 0.0,
            cpuMhz = CpuSpeeds.parse(source.read("/proc/cpuinfo").orEmpty()),
            disks = DiskStats.parse(source.read("/proc/diskstats").orEmpty()),
            networks = NetDev.parse(source.read("/proc/net/dev").orEmpty()),
            gpus = gpuReader.read(nowMillis),
            uidNetBytes = readUidBytes(processes),
        )
    }

    private fun readUidBytes(processes: List<ProcessInfo>): Map<Int, Long> = processes.map { it.uid }.distinct()
        .mapNotNull { uid -> uidBytes(uid)?.let { uid to it } }.toMap()

    fun readProcesses(): List<ProcessInfo> = source.listPids().mapNotNull(::readProcess)

    private fun readProcess(pid: Int): ProcessInfo? {
        val stat = source.read("/proc/$pid/stat")?.let(ProcStat::parse) ?: return null
        val status = parseStatus(source.read("/proc/$pid/status").orEmpty())
        return ProcessInfo(
            pid = pid,
            uid = status["Uid"]?.firstNumber()?.toInt() ?: -1,
            name = readCommandName(pid) ?: stat.comm,
            cpuTicks = stat.cpuTicks,
            residentKb = status["VmRSS"]?.firstNumber() ?: 0L,
            state = stat.state,
            threads = stat.threads,
            ioBytes = readIoBytes(pid),
        )
    }

    /**
     * Android names app processes in argv[0] ("package:process"); the kernel name stops at 15 chars.
     * Programs started from a path keep only the program name.
     */
    private fun readCommandName(pid: Int): String? =
        source.read("/proc/$pid/cmdline")?.substringBefore('\u0000')?.trim()?.substringAfterLast('/')
            ?.takeIf { it.isNotEmpty() }

    /** read_bytes + write_bytes of /proc/<pid>/io: what actually went to the disk. */
    private fun readIoBytes(pid: Int): Long {
        val fields = parseStatus(source.read("/proc/$pid/io") ?: return -1L)
        val read = fields["read_bytes"]?.toLongOrNull() ?: return -1L
        return read + (fields["write_bytes"]?.toLongOrNull() ?: 0L)
    }

    private fun parseStatus(status: String): Map<String, String> = status.lineSequence()
        .mapNotNull { line -> line.split(':', limit = 2).takeIf { it.size == 2 } }
        .associate { (key, value) -> key.trim() to value.trim() }

    private fun String.firstNumber(): Long? = split(WHITESPACE).first().toLongOrNull()
}
