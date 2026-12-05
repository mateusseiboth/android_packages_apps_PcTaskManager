package org.lineageos.pctaskmanager

import android.os.ParcelFileDescriptor
import android.os.ServiceManager

/** Like `dumpsys <name> <args>`: the service writes into a pipe, which is read until it closes. */
object SystemDump {
    fun read(name: String, vararg args: String): String = try {
        val service = ServiceManager.getService(name) ?: return ""
        val (reader, writer) = ParcelFileDescriptor.createPipe()
        writer.use { service.dumpAsync(it.fileDescriptor, arrayOf(*args)) }
        ParcelFileDescriptor.AutoCloseInputStream(reader).use { it.readBytes().decodeToString() }
    } catch (_: Exception) {
        ""
    }
}
