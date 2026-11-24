package org.lineageos.pctaskmanager

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import java.util.concurrent.ConcurrentHashMap
import org.lineageos.pctaskmanager.core.AppCatalog

/** Installed apps from the package manager, with labels and icons cached for the app's lifetime. */
class PackageAppCatalog(private val packageManager: PackageManager) : AppCatalog {
    private val labels = ConcurrentHashMap<String, Label>()
    private val icons = ConcurrentHashMap<String, Bitmap>()

    override fun findLabel(packageName: String): String? =
        labels.getOrPut(packageName) { Label(readLabel(packageName)) }.text

    fun findIcon(packageName: String): Bitmap? = icons[packageName] ?: readIcon(packageName)?.also { icons[packageName] = it }

    private fun readLabel(packageName: String): String? = try {
        packageManager.getApplicationInfo(packageName, 0).loadLabel(packageManager).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun readIcon(packageName: String): Bitmap? = try {
        drawIcon(packageManager.getApplicationIcon(packageName))
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun drawIcon(drawable: Drawable): Bitmap {
        val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, ICON_PX, ICON_PX)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    /** Keeps "not an app" in the cache too, so native processes are not looked up on every refresh. */
    private class Label(val text: String?)

    private companion object {
        const val ICON_PX = 96
    }
}
