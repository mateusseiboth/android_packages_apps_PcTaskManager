package org.lineageos.pctaskmanager

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import org.lineageos.pctaskmanager.core.StartupApp

/**
 * The apps that start with the PC: the ones with a receiver for the boot broadcast. Turning one off disables
 * those receivers (needs CHANGE_COMPONENT_ENABLED_STATE), the way a package manager would.
 */
class StartupController(context: Context) {
    private val packageManager = context.packageManager

    fun readAll(): List<StartupApp> {
        val flags = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE
        return packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_BOOT_COMPLETED), flags)
            .mapNotNull { it.activityInfo }
            .groupBy { it.packageName }
            .mapNotNull { (packageName, receivers) -> buildApp(packageName, receivers.map { it.name to isEnabled(packageName, it.name, it.enabled) }) }
            .sortedBy { it.label.lowercase() }
    }

    fun setEnabled(app: StartupApp, isEnabled: Boolean) {
        val state = TARGET_STATES.getValue(isEnabled)
        app.receivers.forEach { packageManager.setComponentEnabledSetting(ComponentName(app.packageName, it), state, PackageManager.DONT_KILL_APP) }
    }

    private fun buildApp(packageName: String, receivers: List<Pair<String, Boolean>>): StartupApp? {
        val info = runCatching { packageManager.getApplicationInfo(packageName, 0) }.getOrNull() ?: return null
        return StartupApp(
            packageName = packageName,
            label = info.loadLabel(packageManager).toString(),
            receivers = receivers.map { it.first },
            isEnabled = receivers.any { it.second },
            isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0,
        )
    }

    /** The user's setting wins; "default" means what the app's manifest says. */
    private fun isEnabled(packageName: String, className: String, manifestEnabled: Boolean): Boolean {
        val setting = packageManager.getComponentEnabledSetting(ComponentName(packageName, className))
        return SETTING_ENABLED[setting] ?: manifestEnabled
    }

    private companion object {
        val SETTING_ENABLED = mapOf(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED to true,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED to false,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER to false,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED to false,
        )
        val TARGET_STATES = mapOf(
            true to PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            false to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        )
    }
}
