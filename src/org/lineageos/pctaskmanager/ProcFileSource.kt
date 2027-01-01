package org.lineageos.pctaskmanager

import java.io.File
import java.io.IOException
import org.lineageos.pctaskmanager.core.ProcSource

/** The device's /proc and sysfs: the machine's totals and the GPUs and sensors. The processes come from [ProcDaemon]. */
class ProcFileSource(private val root: File = File("/proc")) : ProcSource {
    override fun read(path: String): String? = try {
        File(path).readText()
    } catch (_: IOException) {
        null
    }

    override fun listPids(): List<Int> = root.list().orEmpty().mapNotNull(String::toIntOrNull)
}
