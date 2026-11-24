package org.lineageos.pctaskmanager

import android.app.ActivityManager
import android.content.Context

/** Ends an app the way Settings' "Force stop" does. Needs FORCE_STOP_PACKAGES. */
class AppEnder(context: Context) {
    private val activityManager = context.getSystemService(ActivityManager::class.java)

    fun forceStop(packageName: String) = activityManager.forceStopPackage(packageName)
}
