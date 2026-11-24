package org.lineageos.pctaskmanager.core

/** The /proc/meminfo fields the task manager shows, in kilobytes. */
data class MemInfo(
    val totalKb: Long,
    val freeKb: Long,
    val buffersKb: Long,
    val cachedKb: Long,
    val swapTotalKb: Long,
    val swapFreeKb: Long,
) {
    /** Used, buffers, cached and free, in the order the memory bar draws them. */
    fun memory(): MemoryBar {
        val usedKb = (totalKb - freeKb - buffersKb - cachedKb).coerceAtLeast(0)
        return MemoryBar(totalKb, listOf(usedKb, buffersKb, cachedKb, freeKb))
    }

    /** Used and free swap. */
    fun swap(): MemoryBar {
        val usedKb = (swapTotalKb - swapFreeKb).coerceAtLeast(0)
        return MemoryBar(swapTotalKb, listOf(usedKb, swapFreeKb))
    }

    companion object {
        fun parse(meminfo: String): MemInfo {
            val fields = meminfo.lineSequence()
                .mapNotNull { line -> line.split(':', limit = 2).takeIf { it.size == 2 } }
                .associate { (key, value) -> key.trim() to (value.trim().split(WHITESPACE).first().toLongOrNull() ?: 0L) }
            val field = { key: String -> fields[key] ?: 0L }
            return MemInfo(
                totalKb = field("MemTotal"),
                freeKb = field("MemFree"),
                buffersKb = field("Buffers"),
                // Reclaimable slab is cache the kernel gives back under pressure, like the page cache.
                cachedKb = field("Cached") + field("SReclaimable"),
                swapTotalKb = field("SwapTotal"),
                swapFreeKb = field("SwapFree"),
            )
        }
    }
}

/** A stacked bar: the first segment is the "used" part. */
data class MemoryBar(val totalKb: Long, val segmentsKb: List<Long>) {
    val usedKb get() = segmentsKb.first()
    val usedFraction get() = fractionOf(usedKb)

    fun fractionOf(kb: Long): Double {
        if (totalKb <= 0) return 0.0
        return kb.toDouble() / totalKb
    }
}
