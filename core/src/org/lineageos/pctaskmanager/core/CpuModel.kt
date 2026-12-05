package org.lineageos.pctaskmanager.core

/** The processor's name and how many threads it runs, from /proc/cpuinfo. */
data class CpuModel(val name: String, val threads: Int, val cores: Int = threads) {
    companion object {
        /** Physical cores: the distinct (package, core) pairs the processors report. */
        private fun countCores(fields: List<Pair<String, String>>): Int {
            var packageId = ""
            return fields.mapNotNull { (key, value) ->
                if (key == "physical id") packageId = value
                "$packageId/$value".takeIf { key == "core id" }
            }.distinct().size
        }

        fun parse(cpuinfo: String): CpuModel {
            val fields = cpuinfo.lineSequence()
                .mapNotNull { line -> line.split(':', limit = 2).takeIf { it.size == 2 } }
                .map { (key, value) -> key.trim() to value.trim() }
                .toList()
            val name = fields.firstOrNull { it.first == "model name" }?.second.orEmpty()
            val threads = fields.count { it.first == "processor" }
            val cores = countCores(fields).takeIf { it > 0 } ?: threads
            return CpuModel(name.replace(WHITESPACE, " "), threads.coerceAtLeast(1), cores.coerceAtLeast(1))
        }
    }
}
