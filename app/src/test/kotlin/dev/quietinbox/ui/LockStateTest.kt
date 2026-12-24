package dev.quietinbox.ui

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import org.junit.Assert.assertEquals
import org.junit.Test

/** When "Lock the app" closes the app, in milliseconds since the phone started. */
class LockStateTest {
    private val state = LockState()

    private fun open() = state.apply {
        settingRead(on = true)
        unlocked(now = 1_000_000)
    }

    @Test
    fun nothingIsShownBeforeTheSettingIsKnownAndANewProcessStartsLocked() {
        assertEquals(null, state.locked.value)
        state.settingRead(on = true)
        assertEquals(true, state.locked.value)
    }

    @Test
    fun anAppThatWasNeverLeftInThisProcessIsLocked() {
        assertEquals(true, LockState.absenceExpired(since = null, now = 5))
    }

    @Test
    fun aShortAbsenceDoesNotLock() {
        open().left(2_000_000)
        state.returned(2_015_000)
        assertEquals(false, state.locked.value)
    }

    @Test
    fun aLongerAbsenceLocks() {
        open().left(2_000_000)
        state.returned(2_015_001)
        assertEquals(true, state.locked.value)
    }

    @Test
    fun aClockThatRanBackwardsLocks() {
        open().left(2_000_000)
        state.returned(1_999_999)
        assertEquals(true, state.locked.value)
    }

    /** Android 9 and 10: the PIN has a page of its own, and its answer comes before the app is back in front. */
    @Test
    fun whoTypedThePinOnAnotherPageIsNotAskedAgain() {
        state.settingRead(on = true)
        state.left(2_000_000)
        state.unlocked(2_020_000)
        state.returned(2_020_100)
        assertEquals(false, state.locked.value)
    }

    @Test
    fun withTheSettingOffNothingLocks() {
        state.settingRead(on = false)
        state.left(1)
        state.returned(10_000_000)
        assertEquals(false, state.locked.value)
    }

    /** androidx.biometric 1.1.0, `AuthenticatorUtils.isSupportedCombination`: no "strong or screen lock" on 28 and 29. */
    @Test
    fun android9And10AreAskedForWhatTheySupport() {
        for (sdk in 28..29) assertEquals(BIOMETRIC_WEAK or DEVICE_CREDENTIAL, LockState.authenticators(sdk))
        for (sdk in listOf(26, 27, 30, 36)) assertEquals(BIOMETRIC_STRONG or DEVICE_CREDENTIAL, LockState.authenticators(sdk))
    }
}
