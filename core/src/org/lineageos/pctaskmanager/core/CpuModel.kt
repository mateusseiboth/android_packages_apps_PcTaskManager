package org.lineageos.pctaskmanager.core

/** The processor's name and how many threads it runs, from /proc/cpuinfo. */
data class CpuModel(val name: String, val threads: Int) {
    companion object {
        fun parse(cpuinfo: String): CpuModel {
            val fields = cpuinfo.lineSequence()
                .mapNotNull { line -> line.split(':', limit = 2).takeIf { it.size == 2 } }
                .map { (key, value) -> key.trim() to value.trim() }
                .toList()
            val name = fields.firstOrNull { it.first == "model name" }?.second.orEmpty()
            val threads = fields.count { it.first == "processor" }
            return CpuModel(name.replace(WHITESPACE, " "), threads.coerceAtLeast(1))
        }
    }
}
