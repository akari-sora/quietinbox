package dev.quietinbox.platform.backup

import android.app.LocaleManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.view.View
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.quietinbox.core.model.CaptureOrigin
import dev.quietinbox.core.model.ContentStatus
import dev.quietinbox.core.model.DedupState
import dev.quietinbox.core.model.IdentityConfidence
import dev.quietinbox.core.model.MediaState
import dev.quietinbox.core.model.TimestampQuality
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.db.GapIntervalEntity
import dev.quietinbox.platform.storage.db.MessageEntity
import dev.quietinbox.platform.storage.db.VaultMaintenance
import dev.quietinbox.platform.storage.settings.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ReadableExportResult {
    data class Done(val messages: Int) : ReadableExportResult

    /** The file is missing its end, or was never started. */
    data object Failed : ReadableExportResult
}

/** The one readable export that may run, for every screen that shows it. */
data class ReadableExportState(
    val running: Boolean = false,
    /** How the last one ended, until it was shown. */
    val result: ReadableExportResult? = null,
)

/**
 * Copies for people to read, as a web page or a table: the counterpart of the encrypted backup,
 * which only QuietInbox can open. The file is plain text, which the screen says before the user
 * chooses a place, and so does the web page itself.
 *
 * Pages are read as cancellable vault work and written after that work has ended, so a slow
 * destination never holds up capture or "Delete everything". Nothing unencrypted is written
 * anywhere but to the document the user chose.
 *
 * It belongs to the process and not to the page it was started from: leaving that page used to cut
 * the file short, which nobody was told and the file itself does not show.
 */
@Singleton
class ReadableExportService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val holder: DatabaseHolder,
    private val maintenance: VaultMaintenance,
) {
    /** Test seam: production opens the document the user created. */
    internal var openOutput: (Uri) -> OutputStream? = { context.contentResolver.openOutputStream(it, "wt") }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(ReadableExportState())
    val state: StateFlow<ReadableExportState> = _state.asStateFlow()

    /** Starts writing every conversation, or only [conversationId]. Does nothing while an export runs. */
    fun start(target: Uri, html: Boolean, conversationId: Long? = null) {
        if (_state.getAndUpdate { if (it.running) it else ReadableExportState(running = true) }.running) return
        scope.launch { _state.value = ReadableExportState(result = export(target, html, conversationId)) }
    }

    /** The user has seen how it ended. */
    fun resultShown() = _state.update { it.copy(result = null) }

    /** Writes every conversation, or only [conversationId]. */
    internal suspend fun export(target: Uri, html: Boolean, conversationId: Long? = null): ReadableExportResult = withContext(Dispatchers.IO) {
        try {
            val output = openOutput(target) ?: return@withContext ReadableExportResult.Failed
            output.bufferedWriter(Charsets.UTF_8).use { out ->
                val strings = AppLanguage.localized(context)
                val locale = strings.resources.configuration.locales[0]
                val zone = ZoneId.systemDefault()
                val moment = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).withDecimalStyle(DecimalStyle.of(locale)).withZone(zone)
                val now = System.currentTimeMillis()
                val words = words(strings, locale, moment.format(Instant.ofEpochMilli(now)))
                write(if (html) HtmlWriter(out, words, zone) else CsvWriter(out, words, zone, tableSeparator(region())), strings, moment, conversationId, now)
            }
        } catch (e: CancellationException) {
            // A reset or a restore stops vault work with a cancellation of its own; only the
            // caller's is passed on.
            currentCoroutineContext().ensureActive()
            ReadableExportResult.Failed
        } catch (_: Exception) {
            ReadableExportResult.Failed
        }
    }

    /** The region the device is set to. Android 13 puts the language chosen for the app in front of it. */
    private fun region(): Locale {
        val system = if (Build.VERSION.SDK_INT >= 33) context.getSystemService(LocaleManager::class.java).systemLocales else context.resources.configuration.locales
        return if (system.isEmpty) Locale.getDefault() else system[0]
    }

    private suspend fun write(writer: ReadableWriter, strings: Context, moment: DateTimeFormatter, conversationId: Long?, now: Long): ReadableExportResult {
        writer.begin()
        val ids = conversationId?.let(::listOf) ?: vault { holder.db().conversationDao().idsByActivity() }
        val names = vault { holder.db().sourceDao().all() }.associate { it.packageName to it.displayName }
        fun appName(packageName: String) = names[packageName]?.ifBlank { null } ?: packageName
        var written = 0
        var packageName: String? = null
        for (id in ids) {
            val conversation = vault { holder.db().conversationDao().get(id) } ?: continue
            packageName = conversation.packageName
            var last: MessageEntity? = null
            while (true) {
                val page = vault { holder.db().messageDao().readingPage(id, last?.sortKey ?: Long.MIN_VALUE, last?.id ?: 0L, PAGE, now) }
                if (page.isEmpty()) break
                if (last == null) {
                    writer.conversation(conversation.title ?: strings.getString(R.string.export_untitled), appName(conversation.packageName), identityNote(conversation.identityConfidence, strings))
                }
                for (m in page) writer.message(m.readable(strings))
                written += page.size
                last = page.last()
            }
        }
        // One conversation gets the gaps that may concern it: those of its app and of the whole capture.
        val gaps = vault { holder.db().healthDao().allGaps() }.filter { conversationId == null || it.packageName == null || it.packageName == packageName }
        writer.gaps(gaps.map { ReadableGap(it.startEpochMs ?: it.endEpochMs, it.packageName?.let(::appName), it.sentence(strings, moment)) })
        writer.end()
        return ReadableExportResult.Done(written)
    }

    /** One read as vault work. Refused while a reset or a restore runs, which ends the export. */
    private suspend fun <T : Any?> vault(read: suspend () -> T): T {
        var done = false
        val value = maintenance.work { read().also { done = true } }
        if (!done) throw IOException("vault maintenance")
        @Suppress("UNCHECKED_CAST")
        return value as T
    }

    /** As on the conversation page: who is behind the name is inferred unless a source id proves it. */
    private fun identityNote(confidence: String, strings: Context): String? = when (confidence) {
        IdentityConfidence.VERIFIED_SOURCE_ID.name -> null
        IdentityConfidence.INFERRED_FROM_STREAM.name -> strings.getString(R.string.export_identity_inferred)
        else -> strings.getString(R.string.export_identity_unresolved)
    }

    private fun MessageEntity.readable(strings: Context) = ReadableMessage(
        atEpochMs = sourceTimestampEpochMs ?: observedAtEpochMs,
        sender = when {
            isSelf -> strings.getString(R.string.export_sender_self)
            else -> senderName ?: strings.getString(R.string.export_sender_unknown)
        },
        isSelf = isSelf,
        body = body,
        notes = buildList {
            if (origin == CaptureOrigin.SYNTHETIC.name) add(R.string.export_test)
            if (timestampQuality == TimestampQuality.OBSERVED_ONLY.name) add(R.string.export_time_saved)
            if (dedupState == DedupState.AMBIGUOUS_REPEAT.name) add(R.string.export_repeat)
            if (contentStatus == ContentStatus.PREVIEW_RESTRICTED_SUSPECTED.name) add(R.string.export_preview_hidden)
            if (truncationFlags != null) add(R.string.export_shortened)
            when (mediaState) {
                MediaState.NONE.name -> Unit
                MediaState.LOCAL_COPY.name, MediaState.PENDING.name -> add(R.string.export_image)
                MediaState.PLACEHOLDER_ONLY.name -> add(R.string.export_image_placeholder)
                MediaState.DISABLED_BY_USER.name -> add(R.string.export_image_off)
                else -> add(R.string.export_image_failed)
            }
        }.map(strings::getString) + if (revisionCount > 0) listOf(strings.getString(R.string.export_edited, revisionCount)) else emptyList(),
    )

    private fun GapIntervalEntity.sentence(strings: Context, moment: DateTimeFormatter): String {
        val start = startEpochMs
        val end = endEpochMs
        if (start == null && end == null) return strings.getString(R.string.export_gap_unknown)
        return strings.getString(
            R.string.export_gap,
            start?.let { moment.format(Instant.ofEpochMilli(it)) } ?: strings.getString(R.string.export_time_unknown),
            end?.let { moment.format(Instant.ofEpochMilli(it)) } ?: strings.getString(R.string.export_gap_open),
        )
    }

    private fun words(strings: Context, locale: Locale, savedAt: String) = ReadableWords(
        locale = locale,
        rtl = strings.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL,
        title = strings.getString(R.string.export_title),
        note = strings.getString(R.string.export_note, savedAt),
        colTime = strings.getString(R.string.export_col_time),
        colApp = strings.getString(R.string.export_col_app),
        colConversation = strings.getString(R.string.export_col_conversation),
        colSender = strings.getString(R.string.export_col_sender),
        colText = strings.getString(R.string.export_col_text),
        colNotes = strings.getString(R.string.export_col_notes),
        gapsTitle = strings.getString(R.string.export_gaps_title),
    )

    private companion object {
        const val PAGE = 500
    }
}
