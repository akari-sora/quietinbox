package dev.quietinbox

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import dev.quietinbox.LockedPhone.Companion.ASKED
import dev.quietinbox.LockedPhone.Companion.LONG
import dev.quietinbox.LockedPhone.Companion.MIA
import dev.quietinbox.LockedPhone.Companion.PIN
import dev.quietinbox.core.designsystem.R
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** "Lock the app" on a phone with a real PIN. Android 9 and 10 opened without asking (audit 1.1). */
@RunWith(AndroidJUnit4::class)
class AppLockTest {
    @get:Rule
    val phone = LockedPhone()

    private val lockTitle get() = By.text(phone.text(R.string.lock_title))

    @Test
    fun whoComesBackLateIsAskedAndSeesNothingBefore() {
        phone.openUnlocked()
        phone.leaveForLong()
        phone.comeBack()
        phone.seesPinPage()
        phone.seesNothingOf(MIA)

        // Turning the question down leaves the app closed, with a way to be asked again.
        phone.turnDown()
        phone.see(lockTitle)
        phone.seesNothingOf(MIA)
        phone.see(By.text(phone.text(R.string.lock_button))).click()
        phone.seesPinPage()
        phone.enterPin()
        phone.see(By.text(MIA))
    }

    @Test
    fun aLongTimeOnThePinPageIsNotAnAbsence() {
        phone.openUnlocked()
        phone.leaveForLong()
        phone.comeBack()
        phone.seesPinPage()
        SystemClock.sleep(LONG)
        phone.enterPin()
        phone.see(By.text(MIA))
        withClue("asked a second time") { (phone.device.wait(Until.hasObject(ASKED), 4_000) ?: false) shouldBe false }
        phone.see(By.text(MIA))
    }

    @Test
    fun turningThePhoneOnThePinPageAsksOnceAndOpensNothing() {
        phone.openUnlocked()
        phone.leaveForLong()
        phone.comeBack()
        phone.seesPinPage()
        try {
            phone.device.setOrientationLeft()
            phone.seesPinPage()
            phone.seesNothingOf(MIA)
        } finally {
            phone.device.setOrientationNatural()
        }
        phone.seesPinPage()
        phone.enterPin()
        phone.see(By.text(MIA))
        withClue("asked a second time") { (phone.device.wait(Until.hasObject(ASKED), 4_000) ?: false) shouldBe false }
        phone.device.unfreezeRotation()
    }

    @Test
    fun aShortAbsenceDoesNotAsk() {
        phone.openUnlocked()
        phone.device.pressHome()
        SystemClock.sleep(3_000)
        phone.comeBack()
        phone.see(By.text(MIA))
        withClue("asked") { phone.device.hasObject(ASKED) shouldBe false }
    }

    @Test
    fun withoutAScreenLockTheSwitchRefusesAndSaysWhy() {
        phone.shell("locksettings clear --old $PIN")
        runBlocking { phone.parts.settings().setUiLock(false) }
        phone.openAfresh()
        phone.see(By.text(phone.text(R.string.nav_settings))).click()
        phone.scrollTo(By.text(phone.text(R.string.ui_lock))).click()
        phone.see(By.text(phone.text(R.string.ui_lock_needs_screen_lock)))
        withClue("the lock is on") { runBlocking { phone.parts.settings().current().uiLockEnabled } shouldBe false }
    }

    /** The copies must not become unreachable, but the page may not claim a lock that is not there. */
    @Test
    fun aScreenLockRemovedLaterOpensTheAppAndSettingsSayIt() {
        phone.openUnlocked()
        phone.shell("locksettings clear --old $PIN")
        phone.leaveForLong()
        phone.comeBack()
        phone.see(By.text(MIA))
        phone.see(By.text(phone.text(R.string.nav_settings))).click()
        phone.scrollTo(By.text(phone.text(R.string.ui_lock_not_working)))
    }
}
