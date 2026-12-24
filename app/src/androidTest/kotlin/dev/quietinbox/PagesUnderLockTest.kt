package dev.quietinbox

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import dev.quietinbox.LockedPhone.Companion.LONG
import dev.quietinbox.LockedPhone.Companion.MIA
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.platform.backup.BackupOperation
import dev.quietinbox.platform.backup.BackupResult
import dev.quietinbox.platform.crypto.KeyResult
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import kotlin.math.abs

/** The app lock hides the pages; it does not throw away the place, a chosen file or a running backup (audit 1.5). */
@RunWith(AndroidJUnit4::class)
class PagesUnderLockTest {
    @get:Rule
    val phone = LockedPhone()

    private fun lockAndUnlock() {
        phone.leaveForLong()
        phone.comeBack()
        phone.seesPinPage()
        phone.seesNothingOf(MIA)
        phone.enterPin()
    }

    @Test
    fun theOpenConversationIsStillThereWithItsPlace() {
        phone.openUnlocked()
        phone.see(By.text(MIA)).click()
        phone.see(By.desc(phone.text(R.string.action_back)))
        val list = phone.see(By.scrollable(true))
        // Up into the history, away from where a newly opened conversation begins.
        repeat(3) { list.scroll(Direction.UP, 0.6f) }
        phone.device.waitForIdle()
        val before = messages()
        withClue("messages on the page") { before.isNotEmpty() shouldBe true }

        lockAndUnlock()

        phone.see(By.desc(phone.text(R.string.action_back)))
        phone.device.waitForIdle()
        messages() shouldContain before.first()
    }

    /** Long texts only: names, times and labels are on every page of the conversation. */
    private fun messages(): List<String> {
        SystemClock.sleep(1_000)
        return phone.device.findObjects(By.pkg(phone.context.packageName).clazz("android.widget.TextView")).mapNotNull { it.text }.filter { it.length > 24 }
    }

    /** The way every backup goes: the file picker is another app, and choosing there takes longer than the lock allows. */
    @Test
    fun aBackupAndARestoreSurviveALongTimeInTheFilePicker() {
        val name = phone.context.getString(R.string.backup_file_name, LocalDate.now().toString())
        phone.deleteFromDownloads(name)
        val key = (phone.parts.backups().recoveryKeyText() as KeyResult.Ok).value
        runBlocking { phone.parts.settings().setRecoveryKeyAcknowledged(true) }
        try {
            phone.openUnlocked()
            phone.see(By.text(phone.text(R.string.nav_settings))).click()

            press(R.string.backup_export, R.string.action_export)
            phone.see(SAVE)
            SystemClock.sleep(LONG)
            phone.see(SAVE).click()
            phone.seesPinPage()
            val saved = result(BackupOperation.EXPORT)
            saved.shouldBeInstanceOf<BackupResult.Ok>()
            phone.sizeInDownloads(name).shouldNotBeNull()
            phone.enterPin()
            phone.see(By.textContains(DONE))

            press(R.string.backup_import, R.string.action_restore)
            phone.see(By.text(name))
            SystemClock.sleep(LONG)
            phone.see(By.text(name)).click()
            phone.seesPinPage()
            phone.seesNothingOf(phone.text(R.string.backup_import_key_prompt))
            phone.enterPin()
            phone.see(By.text(phone.text(R.string.backup_import_key_prompt)))
            phone.see(By.clazz("android.widget.EditText")).text = key
            press(beside = phone.see(By.text(phone.text(R.string.action_cancel))), R.string.action_restore)
            phone.see(By.textContains(DONE))
        } finally {
            phone.deleteFromDownloads(name)
        }
    }

    /** The button beside [title] in the list of settings. */
    private fun press(title: Int, action: Int) = press(beside = phone.scrollTo(By.text(phone.text(title))), action)

    /** Several rows and the dialog have a button of the same name. */
    private fun press(beside: UiObject2, action: Int) {
        val y = beside.visibleBounds.centerY()
        phone.device.findObjects(By.text(phone.text(action))).minBy { abs(it.visibleBounds.centerY() - y) }.click()
    }

    private fun result(of: BackupOperation): BackupResult = runBlocking {
        withClue("$of ends") { withTimeout(60_000) { phone.parts.backups().state.first { it.running == null && it.result != null }.result!! } }
    }

    private companion object {
        val SAVE: BySelector = By.res("android:id/button1")

        /** What the line about a finished backup begins with. */
        const val DONE = "Done. Conversations"
    }
}
