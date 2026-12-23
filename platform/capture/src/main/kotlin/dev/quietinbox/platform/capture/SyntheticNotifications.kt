package dev.quietinbox.platform.capture

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.app.Person
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.quietinbox.platform.storage.settings.AppLanguage
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Posts clearly marked synthetic notifications from QuietInbox's own package so users can see the
 * pipeline work before granting access to a real source (plan section 12, L2 in section 15).
 * Only notifications carrying [EXTRA_SYNTHETIC] are captured from our own package; reminders are
 * never captured, which prevents feedback loops.
 */
@Singleton
class SyntheticNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun canPost(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Posts a MessagingStyle conversation with [count] messages and returns the notification id. */
    fun postConversation(count: Int = 3, iconRes: Int): Int {
        ensureChannel()
        val now = System.currentTimeMillis()
        val strings = AppLanguage.localized(context)
        val alice = Person.Builder().setName(strings.getString(R.string.test_person_a)).setKey("synthetic:alice").build()
        val bob = Person.Builder().setName(strings.getString(R.string.test_person_b)).setKey("synthetic:bob").build()
        val me = Person.Builder().setName(strings.getString(R.string.test_person_me)).setKey("synthetic:me").build()
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle(strings.getString(R.string.test_group))
            .setGroupConversation(true)
        val samples = listOf(
            R.string.test_message_1,
            R.string.test_message_2,
            R.string.test_message_3,
            R.string.test_message_repeat,
            R.string.test_message_repeat,
            R.string.test_message_emoji,
        ).map(strings::getString)
        for (i in 0 until count.coerceIn(1, samples.size)) {
            style.addMessage(samples[i], now - (count - i) * 60_000L, if (i % 2 == 0) alice else bob)
        }
        val extras = Bundle().apply { putBoolean(EXTRA_SYNTHETIC, true) }
        val id = SYNTHETIC_ID
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(iconRes)
            .setStyle(style)
            .setShortcutId("synthetic-conversation")
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .addExtras(extras)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        // Checked here, in the same method as notify(): lint's MissingPermission is a hard error.
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return id
        // A plain try, not runCatching: lint only sees the permission check through a direct call.
        try {
            NotificationManagerCompat.from(context).notify(SYNTHETIC_TAG, id, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
        return id
    }

    /** Posts a single big-text message (simulates a plain source without MessagingStyle). */
    fun postPlain(title: String, body: String, iconRes: Int, tag: String = "synthetic-plain"): Int {
        ensureChannel()
        val extras = Bundle().apply { putBoolean(EXTRA_SYNTHETIC, true) }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(iconRes)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .addExtras(extras)
            .setAutoCancel(true)
            .build()
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return SYNTHETIC_ID + 1
        try {
            NotificationManagerCompat.from(context).notify(tag, SYNTHETIC_ID + 1, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
        return SYNTHETIC_ID + 1
    }

    fun cancelAll() {
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(SYNTHETIC_TAG, SYNTHETIC_ID)
        nm.cancel("synthetic-plain", SYNTHETIC_ID + 1)
    }

    private fun ensureChannel() {
        val nm = context.getSystemService(NotificationManager::class.java)
        val strings = AppLanguage.localized(context)
        // Creating it again changes only the name and the description, so both follow the language.
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, strings.getString(R.string.test_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = strings.getString(R.string.test_channel_description)
            },
        )
    }

    companion object {
        const val EXTRA_SYNTHETIC = "dev.quietinbox.synthetic"
        const val CHANNEL_ID = "quietinbox.synthetic"
        const val SYNTHETIC_TAG = "synthetic-conversation"
        const val SYNTHETIC_ID = 4_242
    }
}
