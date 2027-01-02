package org.lineageos.pctaskmanager.core

import kotlin.math.pow

/** A disk's counters from /proc/diskstats: bytes moved and the time it was busy, since boot. */
data class DiskCounters(val name: String, val readBytes: Long, val writeBytes: Long, val busyMillis: Long)

/** A network interface's counters from /proc/net/dev, since boot. */
data class NetCounters(val name: String, val rxBytes: Long, val txBytes: Long)

/**
 * What the GPU driver exposes in sysfs. amdgpu reports a load, its dedicated video memory (VRAM) and the system memory it
 * maps (GTT, the shared memory an integrated GPU mostly lives in); i915 and xe a load worked out from their idle counter;
 * nouveau reports neither, so [busyPercent] is null for it and the GPU still shows with its driver and temperature.
 * [card] is the DRM card's folder name (card0), which tells two GPUs apart.
 */
data class GpuReading(
    val name: String,
    val busyPercent: Double?,
    val vramUsedKb: Long,
    val vramTotalKb: Long,
    val driver: String = "",
    val temperatureCelsius: Double? = null,
    val gttUsedKb: Long = 0L,
    val gttTotalKb: Long = 0L,
    val card: String = "",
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

/** One reading of a counter that grows while the GPU sits idle, in milliseconds, and when it was taken. */
private data class IdleSample(val idleMillis: Long, val timeMillis: Long)

/**
 * How one driver tells how busy its GPU is, from files any app can read. [read] gets the card's folder (/sys/class/drm/cardN)
 * and returns the load in percent, or null when the driver exposes nothing or there is no earlier reading to compare to.
 */
private fun interface GpuLoadStrategy {
    fun read(source: ProcSource, card: String, nowMillis: Long): Double?
}

/** amdgpu reports the load itself. */
private object DirectLoad : GpuLoadStrategy {
    override fun read(source: ProcSource, card: String, nowMillis: Long): Double? =
        source.read("$card/device/gpu_busy_percent")?.trim()?.toDoubleOrNull()
}

/**
 * i915 and xe have no load file, but both count how long the GPU stayed idle (RC6 for i915, the GT idle state for xe).
 * The load is the share of the time between two readings that the counters did not advance. The per engine numbers of
 * /proc/<pid>/fdinfo (drm-engine-*) are not used: those files belong to each process's owner and an app cannot read them.
 *
 * The idle time is the sum of every [counters] file found in the first of [folders] that has one. Ivy Bridge also has
 * the deeper RC6p and RC6pp states and the hardware moves a sleeping GPU into them, so its rc6 counter stays flat while
 * rc6p grows; reading rc6 alone showed an idle GPU at 100% (#800). Only one folder is read: gt/gt0 and the legacy
 * power folder report the same counters, and adding both would count the idle time twice.
 */
private class IdleResidencyLoad(
    private val folders: List<String>,
    private val counters: List<String>,
    private val enableFlags: List<String> = emptyList(),
) : GpuLoadStrategy {
    private val before = HashMap<String, IdleSample>()
    private val moved = HashSet<String>()

    override fun read(source: ProcSource, card: String, nowMillis: Long): Double? {
        if (isIdleStateOff(source, card)) return null
        val idleMillis = folders.firstNotNullOfOrNull { readIdleMillis(source, "$card/$it") } ?: return null
        val old = before.put(card, IdleSample(idleMillis, nowMillis)) ?: return null
        if (idleMillis != old.idleMillis) moved.add(card)
        // Counters that never advanced, all of them summed, are an idle state that is off (i915.enable_rc6=0), not a GPU
        // at 100%. One flat counter next to one that grows (rc6 beside rc6p on Ivy Bridge) is a GPU that sleeps.
        if (card !in moved) return null
        val elapsed = nowMillis - old.timeMillis
        return percentBusy(idleMillis - old.idleMillis, elapsed)
    }

    /** The summed idle time of the [counters] present in [folder], or null when the folder has none of them. */
    private fun readIdleMillis(source: ProcSource, folder: String): Long? =
        counters.mapNotNull { source.read("$folder/$it")?.trim()?.toLongOrNull() }.takeIf { it.isNotEmpty() }?.sum()

    private fun isIdleStateOff(source: ProcSource, card: String): Boolean =
        enableFlags.firstNotNullOfOrNull { source.read("$card/$it")?.trim()?.toLongOrNull() } == 0L

    private fun percentBusy(idleDelta: Long, elapsed: Long): Double? {
        if (elapsed <= 0L || idleDelta < 0L) return null
        return (PERCENT - PERCENT * idleDelta / elapsed).coerceIn(0.0, PERCENT)
    }

    private companion object {
        const val PERCENT = 100.0
    }
}

/**
 * Reads every GPU: each DRM card (/sys/class/drm/cardN) with a vendor id, in card order. Only the cardN folders are
 * read, so render nodes (renderD128) and connectors (card0-DP-1) never count a GPU twice, and simpledrm, with no
 * vendor id, is left out. A PC with an integrated and a discrete GPU shows both (#722); a card without a load
 * (nouveau, which exports no counter in 7.2) still shows (#229).
 * Keep one reader for the whole run: the idle counters need the earlier reading.
 */
class GpuReader(private val source: ProcSource) {
    private val vendors = mapOf("0x1002" to "AMD", "0x10de" to "NVIDIA", "0x8086" to "Intel")

    // Per driver; the card's own file wins, so a driver not listed here still works when it has gpu_busy_percent.
    private val loadByDriver = mapOf(
        "amdgpu" to DirectLoad,
        "i915" to IdleResidencyLoad(
            listOf("gt/gt0", "power"),
            listOf("rc6_residency_ms", "rc6p_residency_ms", "rc6pp_residency_ms"),
            listOf("gt/gt0/rc6_enable", "power/rc6_enable"),
        ),
        "xe" to IdleResidencyLoad(listOf("device/tile0/gt0/gtidle"), listOf("idle_residency_ms")),
    )

    fun read(nowMillis: Long = 0L): List<GpuReading> = (0 until MAX_CARDS).mapNotNull { readCard(it, nowMillis) }

    private fun readCard(index: Int, nowMillis: Long): GpuReading? {
        val card = "/sys/class/drm/card$index"
        val device = "$card/device"
        val vendorId = source.read("$device/vendor")?.trim() ?: return null
        val driver = readDriver(device)
        val busy = (loadByDriver[driver] ?: DirectLoad).read(source, card, nowMillis)
        val name = "${vendors[vendorId].orEmpty()} GPU".trim()
        return GpuReading(
            name,
            busy,
            readKb(device, "mem_info_vram_used"),
            readKb(device, "mem_info_vram_total"),
            driver,
            readTemperature(device),
            readKb(device, "mem_info_gtt_used"),
            readKb(device, "mem_info_gtt_total"),
            "card$index",
        )
    }

    /**
     * One of amdgpu's memory files, in bytes, as KB; 0 when the driver has none. i915 and xe have no such file for the
     * system memory an integrated GPU uses: only /proc/<pid>/fdinfo tells it (drm-total-system0 for i915,
     * drm-total-system for xe), and an app cannot read other processes' fdinfo.
     */
    private fun readKb(device: String, file: String): Long =
        (source.read("$device/$file")?.trim()?.toLongOrNull() ?: 0L) / BYTES_PER_KB

    private fun readDriver(device: String): String = source.read("$device/uevent").orEmpty().lineSequence()
        .firstOrNull { it.startsWith(DRIVER_KEY) }?.removePrefix(DRIVER_KEY)?.trim().orEmpty()

    /** The hwmon folder's number differs between PCs: the first one with a temperature, in millidegrees. */
    private fun readTemperature(device: String): Double? = (0 until MAX_HWMONS).firstNotNullOfOrNull { index ->
        source.read("$device/hwmon/hwmon$index/temp1_input")?.trim()?.toDoubleOrNull()
    }?.div(MILLIDEGREES)

    private companion object {
        const val MAX_CARDS = 8
        const val MAX_HWMONS = 16
        const val MILLIDEGREES = 1000.0
        const val DRIVER_KEY = "DRIVER="
        const val BYTES_PER_KB = 1024L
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
    val gttUsedKb: Long = 0L,
    val gttTotalKb: Long = 0L,
    val card: String = "",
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
    val gpus: List<GpuState>,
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
            gpus = sample.gpus.map(::gpuState),
        )
    }

    private fun gpuState(gpu: GpuReading) = GpuState(
        gpu.name,
        gpu.busyPercent,
        gpu.busyPercent?.let { trail("gpu:${gpu.card}").add(it) }.orEmpty(),
        gpu.vramUsedKb,
        gpu.vramTotalKb,
        gpu.driver,
        gpu.temperatureCelsius,
        gpu.gttUsedKb,
        gpu.gttTotalKb,
        gpu.card,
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
