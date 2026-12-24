package dev.quietinbox

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import dagger.hilt.android.EntryPointAccessors
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.debug.AppParts
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource
import java.io.File
import java.util.Locale

/**
 * The whole app on a phone with a PIN, driven from outside like a hand would: what is on the screen
 * is read from every window, so a page that only looks covered counts as shown.
 */
class LockedPhone : ExternalResource() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context: Context = instrumentation.targetContext
    val device: UiDevice = UiDevice.getInstance(instrumentation)
    val parts: AppParts = EntryPointAccessors.fromApplication(context, AppParts::class.java)

    override fun before() {
        device.wakeUp()
        shell("svc power stayon true")
        shell("wm dismiss-keyguard")
        shell("locksettings clear --old $PIN")
        shell("locksettings set-pin $PIN")
        withClue("the PIN") { isSecure() shouldBe true }
        runBlocking {
            parts.settings().clearAll()
            parts.settings().setOnboardingCompleted(true)
            parts.settings().setUiLock(true)
            parts.demoData().clear()
            parts.demoData().seed(locale = Locale.ENGLISH)
        }
    }

    override fun after() {
        device.pressHome()
        shell("locksettings clear --old $PIN")
        runBlocking {
            parts.demoData().clear()
            parts.settings().clearAll()
        }
    }

    fun shell(command: String): String = device.executeShellCommand(command)

    fun isSecure() = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun text(id: Int): String = context.getString(id)

    /** The app as a new visit begins: no page of an earlier test is left. */
    fun openAfresh() = open(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    /** The app as the launcher or Recents bring it back. */
    fun comeBack() = open(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    private fun open(flags: Int) = context.startActivity(checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName)).setFlags(flags))

    /** Away for longer than the lock allows. */
    fun leaveForLong() {
        device.pressHome()
        SystemClock.sleep(LONG)
    }

    /** Opens the app afresh behind its lock and unlocks it, whatever an earlier test left. */
    fun openUnlocked() {
        openAfresh()
        if (device.wait(Until.hasObject(ASKED), 5_000) == true) enterPin()
        see(By.text(MIA))
    }

    fun seesPinPage() = withClue("Android asks for the PIN") { device.wait(Until.hasObject(ASKED), WAIT) shouldBe true }

    fun enterPin() {
        shell("input text $PIN")
        shell("input keyevent ENTER")
        withClue("the PIN page closes") { device.wait(Until.gone(ASKED), WAIT) shouldBe true }
    }

    /** Back on the PIN page; the first one may only close the keyboard. */
    fun turnDown() {
        repeat(3) {
            device.pressBack()
            if (device.wait(Until.gone(ASKED), 2_000) == true) return
        }
        withClue("the PIN page closes") { device.hasObject(ASKED) shouldBe false }
    }

    fun see(what: BySelector): UiObject2 = withClue("on the screen: $what") {
        device.wait(Until.findObject(what), WAIT).also { it shouldNotBe null }
    }

    fun seesNothingOf(vararg texts: String) {
        for (t in texts) withClue("must not be on the screen: $t") { device.hasObject(By.textContains(t)) shouldBe false }
    }

    /** Scrolls the page until [what] is on it, clear of the bottom bar. */
    fun scrollTo(what: BySelector): UiObject2 {
        repeat(25) {
            device.findObject(what)?.let { if (it.visibleBounds.bottom < device.displayHeight * 3 / 4) return it }
            val page = see(By.scrollable(true))
            page.setGestureMargins(page.visibleBounds.width() / 3, page.visibleBounds.height() / 4, page.visibleBounds.width() / 3, page.visibleBounds.height() / 4)
            page.scroll(Direction.DOWN, 0.5f)
            device.waitForIdle()
        }
        return see(what)
    }

    /** A file in Downloads, seen by the shell: the app itself may not look. */
    fun sizeInDownloads(name: String): Long? = shell("stat -c %s ${download(name)}").trim().toLongOrNull()

    fun deleteFromDownloads(name: String) = shell("rm -f ${download(name)}")

    private fun download(name: String) = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name).path

    companion object {
        const val PIN = "2580"
        const val WAIT = 15_000L

        /** The app allows 15 seconds, and Android 16 tells it more than a second late that it was left. */
        const val LONG = 18_000L
        const val MIA = "Mia Lin"

        /** The title the app gives the system's page. */
        val ASKED: BySelector get() = By.text(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.lock_prompt_title))
    }
}
