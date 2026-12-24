package dev.quietinbox.ui

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * When the app is locked, without Android, so every case can be tested. The times are milliseconds
 * since the phone started (`SystemClock.elapsedRealtime`): nobody can set that clock back.
 */
internal class LockState {
    /** null until the lock setting is known; the UI shows nothing sensitive before that. */
    private val _locked = MutableStateFlow<Boolean?>(null)
    val locked: StateFlow<Boolean?> = _locked

    @Volatile
    private var enabled = false

    /** When the app was left or last unlocked, whichever came later; null in a new process. */
    @Volatile
    private var openUntil: Long? = null

    fun settingRead(on: Boolean) {
        enabled = on
        when {
            !on -> _locked.value = false
            _locked.value == null -> _locked.value = true // cold start with the lock on
        }
    }

    fun left(now: Long) {
        openUntil = now
    }

    fun returned(now: Long) {
        if (enabled && absenceExpired(openUntil, now)) _locked.value = true
    }

    /**
     * Counts as presence: on Android 9 and 10 the PIN has a page of its own. Who needs longer for it
     * than the grace time came back to a locked app and was asked a second time.
     */
    fun unlocked(now: Long) {
        openUntil = now
        _locked.value = false
    }

    companion object {
        /** Returning within this window does not re-lock (e.g. after a share sheet). */
        const val GRACE_MS = 15_000L

        /** A clock that runs backwards is not a short absence. */
        fun absenceExpired(since: Long?, now: Long): Boolean = since == null || now - since !in 0..GRACE_MS

        /**
         * What may open the app. Android 9 and 10 do not know "strong biometric or screen lock":
         * androidx.biometric answers "unsupported" for that pair although a PIN is set.
         */
        fun authenticators(sdk: Int): Int = (if (sdk == 28 || sdk == 29) BIOMETRIC_WEAK else BIOMETRIC_STRONG) or DEVICE_CREDENTIAL
    }
}
