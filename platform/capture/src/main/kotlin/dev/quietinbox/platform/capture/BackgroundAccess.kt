package dev.quietinbox.platform.capture

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.quietinbox.core.model.BackgroundUse
import dev.quietinbox.core.model.DeviceMaker
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether Android lets QuietInbox run in the background, and where the user can change it. It only
 * reads state and opens settings screens: asking for the exemption directly needs a permission that
 * Google Play reserves for other kinds of apps.
 */
@Singleton
class BackgroundAccess @Inject constructor(
    @ApplicationContext private val context: Context,
    private val listenerAccess: ListenerAccess,
) {
    val maker: DeviceMaker = DeviceMaker.of(Build.MANUFACTURER, Build.BRAND)

    /** The brand as printed on the device: "Redmi", not "Xiaomi". */
    val deviceName: String = Build.BRAND.replaceFirstChar { it.uppercaseChar() }

    fun use(): BackgroundUse {
        val restricted = Build.VERSION.SDK_INT >= 28 &&
            context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true
        return when {
            restricted -> BackgroundUse.RESTRICTED
            context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true -> BackgroundUse.UNRESTRICTED
            else -> BackgroundUse.OPTIMIZED
        }
    }

    fun openAppInfo(from: Context): Boolean = open(from, listenerAccess.appInfoIntent())

    /** The list of apps and their battery optimisation; App info where a device has no such list. */
    fun openBatterySettings(from: Context): Boolean =
        open(from, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) || openAppInfo(from)

    private fun open(from: Context, intent: Intent): Boolean = try {
        from.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
