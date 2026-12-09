package org.lineageos.pctaskmanager.core

import kotlin.math.pow

/** A disk's counters from /proc/diskstats: bytes moved and the time it was busy, since boot. */
data class DiskCounters(val name: String, val readBytes: Long, val writeBytes: Long, val busyMillis: Long)

/** A network interface's counters from /proc/net/dev, since boot. */
data class NetCounters(val name: String, val rxBytes: Long, val txBytes: Long)

/**
 * What the GPU driver exposes in sysfs. Only some drivers report a load (amdgpu) or video memory; nouveau and i915
 * report neither, so [busyPercent] is null for them and the GPU still shows with its driver and temperature.
 */
data class GpuReading(
    val name: String,
    val busyPercent: Double?,
    val vramUsedKb: Long,
    val vramTotalKb: Long,
    val driver: String = "",
    val temperatureCelsius: Double? = null,
)

object DiskStats {
    private const val SECTOR_BYTES = 512L
    private val WHOLE_DISK = Regex("""^(sd[a-z]+|vd[a-z]+|xvd[a-z]+|hd[a-z]+|nvme\d+n\d+|mmcblk\d+)$""")

    // After the name: reads, merged, sectors read, ms reading, writes, merged, sectors written, ms writing, in flight, ms busy.
    private const val SECTORS_READ = 2
    private const val SECTORS_WRITTEN = 6
    private const val BUSY_MILLIS = 9

    /** The whole disks only: partitions, loop devices and RAM disks would count the same bytes twice or not at all. */
    fun parse(diskstats: String): List<DiskCounters> = diskstats.lineSequence().mapNotNull { line ->
        val columns = line.trim().split(WHITESPACE)
        val name = columns.getOrNull(2)?.takeIf { WHOLE_DISK.matches(it) } ?: return@mapNotNull null
        val values = columns.drop(3).map { it.toLongOrNull() ?: 0L }
        if (values.size <= BUSY_MILLIS) return@mapNotNull null
        DiskCounters(name, values[SECTORS_READ] * SECTOR_BYTES, values[SECTORS_WRITTEN] * SECTOR_BYTES, values[BUSY_MILLIS])
    }.toList()
}

object NetDev {
    private val IGNORED_PREFIXES = listOf("lo", "dummy", "ifb", "sit", "ip6", "tunl", "ip_vti")
    private const val RX_BYTES = 0
    private const val TX_BYTES = 8

    fun parse(netdev: String): List<NetCounters> = netdev.lineSequence().mapNotNull { line ->
        val parts = line.split(':', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        val name = parts[0].trim()
        if (IGNORED_PREFIXES.any { name.startsWith(it) }) return@mapNotNull null
        val values = parts[1].trim().split(WHITESPACE).map { it.toLongOrNull() ?: 0L }
        if (values.size <= TX_BYTES) return@mapNotNull null
        NetCounters(name, values[RX_BYTES], values[TX_BYTES])
    }.toList()
}

object CpuSpeeds {
    /** The current clock of each logical processor, in MHz, from the "cpu MHz" lines of /proc/cpuinfo. */
    fun parse(cpuinfo: String): List<Double> = cpuinfo.lineSequence()
        .mapNotNull { line -> line.split(':', limit = 2).takeIf { it.size == 2 && it[0].trim() == "cpu MHz" } }
        .mapNotNull { it[1].trim().toDoubleOrNull() }
        .toList()
}

/**
 * Reads the GPU: the first DRM card that reports a load, or else the first one with a vendor id. A card without a load
 * (nouveau, i915) used to be skipped, and a PC with only such a GPU showed none (#229).
 */
class GpuReader(private val source: ProcSource) {
    private val vendors = mapOf("0x1002" to "AMD", "0x10de" to "NVIDIA", "0x8086" to "Intel")

    fun read(): GpuReading? {
        val cards = (0 until MAX_CARDS).mapNotNull(::readCard)
        return cards.firstOrNull { it.busyPercent != null } ?: cards.firstOrNull()
    }

    private fun readCard(index: Int): GpuReading? {
        val device = "/sys/class/drm/card$index/device"
        val vendorId = source.read("$device/vendor")?.trim() ?: return null
        val busy = source.read("$device/gpu_busy_percent")?.trim()?.toDoubleOrNull()
        val used = source.read("$device/mem_info_vram_used")?.trim()?.toLongOrNull() ?: 0L
        val total = source.read("$device/mem_info_vram_total")?.trim()?.toLongOrNull() ?: 0L
        val name = "${vendors[vendorId].orEmpty()} GPU".trim()
        return GpuReading(name, busy, used / 1024, total / 1024, readDriver(device), readTemperature(device))
    }

    private fun readDriver(device: String): String = source.read("$device/uevent").orEmpty().lineSequence()
        .firstOrNull { it.startsWith(DRIVER_KEY) }?.removePrefix(DRIVER_KEY)?.trim().orEmpty()

    /** The hwmon folder's number differs between PCs: the first one with a temperature, in millidegrees. */
    private fun readTemperature(device: String): Double? = (0 until MAX_HWMONS).firstNotNullOfOrNull { index ->
        source.read("$device/hwmon/hwmon$index/temp1_input")?.trim()?.toDoubleOrNull()
    }?.div(MILLIDEGREES)

    private companion object {
        const val MAX_CARDS = 4
        const val MAX_HWMONS = 16
        const val MILLIDEGREES = 1000.0
        const val DRIVER_KEY = "DRIVER="
    }
}

/** The last [size] values of one measure, newest last. */
class Trail(private val size: Int) {
    private var values = emptyList<Double>()

    fun add(value: Double): List<Double> {
        values = (values + value).takeLast(size)
        return values
    }
}

/** A chart's top value for a rate: the first round step (100 KB, 200 KB, 500 KB, 1 MB, 2 MB, 5 MB, 10 MB...) above the peak. */
object RateScale {
    private const val KB = 1024.0
    private val STEPS = listOf(100.0 * KB, 200.0 * KB, 500.0 * KB) +
        (0..STEP_DECADES).flatMap { decade -> listOf(1.0, 2.0, 5.0).map { it * 10.0.pow(decade) * KB * KB } }

    fun ceiling(peak: Double): Double = STEPS.firstOrNull { it >= peak } ?: peak
}

private const val STEP_DECADES = 4

data class DiskState(
    val name: String,
    val activePercent: Double,
    val readBytesPerSecond: Double,
    val writeBytesPerSecond: Double,
    val activeHistory: List<Double>,
    val readHistory: List<Double>,
    val writeHistory: List<Double>,
)

data class NetworkState(
    val name: String,
    val receiveBytesPerSecond: Double,
    val sendBytesPerSecond: Double,
    val receiveHistory: List<Double>,
    val sendHistory: List<Double>,
)

data class GpuState(
    val name: String,
    val busyPercent: Double?,
    val busyHistory: List<Double>,
    val vramUsedKb: Long,
    val vramTotalKb: Long,
    val driver: String = "",
    val temperatureCelsius: Double? = null,
)

/** The machine-wide numbers of the Performance page. */
data class PerformanceState(
    val speedMhz: Double,
    val maxSpeedMhz: Double,
    val processCount: Int,
    val threadCount: Int,
    val uptimeSeconds: Long,
    val memoryHistory: List<Double>,
    val disks: List<DiskState>,
    val networks: List<NetworkState>,
    val gpu: GpuState?,
)

/** Turns the counters of two samples into rates and keeps their histories. */
internal class PerformanceTracker(private val historySize: Int) {
    private val trails = HashMap<String, Trail>()
    private var maxSpeed = 0.0

    fun onSample(before: SystemSample?, sample: SystemSample, memoryPercent: Double): PerformanceState {
        val seconds = before?.let { (sample.timeMillis - it.timeMillis) / 1000.0 }?.takeIf { it > 0 } ?: 0.0
        val speed = sample.cpuMhz.average().takeIf { sample.cpuMhz.isNotEmpty() } ?: 0.0
        maxSpeed = maxOf(maxSpeed, sample.cpuMhz.maxOrNull() ?: 0.0)
        return PerformanceState(
            speedMhz = speed,
            maxSpeedMhz = maxSpeed,
            processCount = sample.processes.size,
            threadCount = sample.processes.sumOf { it.threads },
            uptimeSeconds = sample.uptimeSeconds.toLong(),
            memoryHistory = trail("memory").add(memoryPercent),
            disks = sample.disks.map { diskState(before?.disks?.firstOrNull { old -> old.name == it.name }, it, seconds) },
            networks = sample.networks.map { networkState(before?.networks?.firstOrNull { old -> old.name == it.name }, it, seconds) },
            gpu = sample.gpu?.let(::gpuState),
        )
    }

    private fun gpuState(gpu: GpuReading) = GpuState(
        gpu.name,
        gpu.busyPercent,
        gpu.busyPercent?.let { trail("gpu").add(it) }.orEmpty(),
        gpu.vramUsedKb,
        gpu.vramTotalKb,
        gpu.driver,
        gpu.temperatureCelsius,
    )

    private fun diskState(old: DiskCounters?, now: DiskCounters, seconds: Double): DiskState {
        val read = rateOf(old?.readBytes, now.readBytes, seconds)
        val write = rateOf(old?.writeBytes, now.writeBytes, seconds)
        val active = rateOf(old?.busyMillis, now.busyMillis, seconds) / 10.0
        return DiskState(
            now.name,
            active.coerceIn(0.0, 100.0),
            read,
            write,
            trail("disk:${now.name}:active").add(active.coerceIn(0.0, 100.0)),
            trail("disk:${now.name}:read").add(read),
            trail("disk:${now.name}:write").add(write),
        )
    }

    private fun networkState(old: NetCounters?, now: NetCounters, seconds: Double): NetworkState {
        val receive = rateOf(old?.rxBytes, now.rxBytes, seconds)
        val send = rateOf(old?.txBytes, now.txBytes, seconds)
        return NetworkState(now.name, receive, send, trail("net:${now.name}:rx").add(receive), trail("net:${now.name}:tx").add(send))
    }

    private fun rateOf(before: Long?, now: Long, seconds: Double): Double {
        if (before == null || seconds <= 0) return 0.0
        return (now - before).coerceAtLeast(0) / seconds
    }

    private fun trail(key: String) = trails.getOrPut(key) { Trail(historySize) }
}
