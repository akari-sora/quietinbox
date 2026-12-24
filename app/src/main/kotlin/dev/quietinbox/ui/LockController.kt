package dev.quietinbox.ui

import android.os.Build
import android.os.SystemClock
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dev.quietinbox.platform.storage.settings.ScreenLock
import dev.quietinbox.platform.storage.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * UI gate only (plan section 9): when the user enables "lock the app", content is hidden until
 * the device credential or a biometric succeeds. Capture and encryption are unaffected.
 */
@Singleton
class LockController @Inject constructor(
    private val screenLock: ScreenLock,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val state = LockState()
    val locked: StateFlow<Boolean?> = state.locked

    init {
        scope.launch { settings.settings.collect { state.settingRead(it.uiLockEnabled) } }
    }

    fun onForeground() = state.returned(SystemClock.elapsedRealtime())

    fun onBackground() = state.left(SystemClock.elapsedRealtime())

    fun prompt(activity: FragmentActivity, title: String) {
        if (!screenLock.isSet()) {
            // The phone itself is open to everybody: there is nothing to ask for, and the copies
            // must not become unreachable. Settings says so below the switch. Every other reason
            // why Android cannot ask leaves the app locked.
            state.unlocked(SystemClock.elapsedRealtime())
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) =
                    state.unlocked(SystemClock.elapsedRealtime())
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setAllowedAuthenticators(LockState.authenticators(Build.VERSION.SDK_INT))
            .setConfirmationRequired(false)
            .build()
        prompt.authenticate(info)
    }
}
