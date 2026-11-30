package org.lineageos.pctaskmanager

import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import android.os.ServiceManager
import android.os.UserHandle
import java.io.File
import java.io.IOException
import org.lineageos.pctaskmanager.core.Wakelock
import org.lineageos.pctaskmanager.core.WakelockParser

/**
 * What keeps the PC awake: the power manager's partial wakelocks (its dump, which the app may ask for
 * with the DUMP permission) and the kernel's active wakeup sources (debugfs, where it can be read).
 */
class WakelockReader(context: Context) {
    private val packageManager = context.packageManager

    fun readAll(): List<Wakelock> = (readFramework() + readKernel()).sortedByDescending { it.activeMillis }

    /**
     * The owner of [uid] as a label: the app's, or the uid's name for system processes. Asked for as the same app
     * of this user: system processes run as user 0, and asking about another user's uid needs a permission.
     */
    fun findOwner(uid: Int): String? {
        if (uid < 0) return null
        return runCatching { readOwner(UserHandle.getUid(UserHandle.myUserId(), UserHandle.getAppId(uid))) }.getOrNull()
    }

    private fun readOwner(uid: Int): String? {
        val packages = packageManager.getPackagesForUid(uid).orEmpty()
        val label = packages.firstOrNull()?.let(::readLabel)
        return label ?: packageManager.getNameForUid(uid)
    }

    private fun readFramework(): List<Wakelock> = WakelockParser.parseFramework(dumpPower())

    private fun readKernel(): List<Wakelock> =
        KERNEL_TABLES.firstNotNullOfOrNull(::readText)?.let(WakelockParser::parseKernel).orEmpty()

    /** Like `dumpsys power`: the service writes into a pipe, which is read until it closes. */
    private fun dumpPower(): String = try {
        val service = ServiceManager.getService("power") ?: return ""
        val (reader, writer) = ParcelFileDescriptor.createPipe()
        writer.use { service.dumpAsync(it.fileDescriptor, emptyArray()) }
        ParcelFileDescriptor.AutoCloseInputStream(reader).use { it.readBytes().decodeToString() }
    } catch (_: Exception) {
        ""
    }

    private fun readText(path: String): String? = try {
        File(path).readText()
    } catch (_: IOException) {
        null
    }

    private fun readLabel(packageName: String): String? = try {
        packageManager.getApplicationInfo(packageName, 0).loadLabel(packageManager).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private companion object {
        val KERNEL_TABLES = listOf("/sys/kernel/debug/wakeup_sources", "/d/wakeup_sources")
    }
}
