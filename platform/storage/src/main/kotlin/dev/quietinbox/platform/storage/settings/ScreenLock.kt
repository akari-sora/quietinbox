package dev.quietinbox.platform.storage.settings

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The phone's own PIN, pattern or password, which "Lock the app" asks for. */
@Singleton
class ScreenLock @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun isSet(): Boolean = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    /** Android's page to choose one; its security page where that one is missing. */
    fun openSettings(from: Context) {
        for (action in listOf(DevicePolicyManager.ACTION_SET_NEW_PASSWORD, Settings.ACTION_SECURITY_SETTINGS, Settings.ACTION_SETTINGS)) {
            try {
                from.startActivity(Intent(action))
                return
            } catch (_: ActivityNotFoundException) {
                // Not on this build: try the next one.
            } catch (_: SecurityException) {
                // Some makers do not let other apps open it.
            }
        }
    }
}
