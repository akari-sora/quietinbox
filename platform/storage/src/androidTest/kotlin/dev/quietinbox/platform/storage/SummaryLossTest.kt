package dev.quietinbox.platform.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.identity.IdentityResolver
import dev.quietinbox.core.model.KnownSources
import dev.quietinbox.core.model.NotificationShape
import dev.quietinbox.core.parser.StandardParser
import dev.quietinbox.core.reconcile.Reconciler
import dev.quietinbox.core.testing.Fixtures
import dev.quietinbox.platform.crypto.KeyMaterial
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.db.SummaryObservationEntity
import dev.quietinbox.platform.storage.repo.AnalyticsRepository
import dev.quietinbox.platform.storage.repo.HealthRepository
import dev.quietinbox.platform.storage.repo.InboxRepository
import dev.quietinbox.platform.storage.repo.IngestRepository
import dev.quietinbox.platform.storage.retention.MediaDirectory
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * "Held only a summary. Its messages were not saved." has to be true. Android demands a group summary
 * beside the chats of an app that groups, so most summaries stand for messages that are here.
 */
@RunWith(AndroidJUnit4::class)
class SummaryLossTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var holder: DatabaseHolder
    private lateinit var ingest: IngestRepository
    private lateinit var inbox: InboxRepository
    private var events = 0

    @Before
    fun setUp() {
        wipe()
        holder = DatabaseHolder(context, KeyMaterial(context))
        ingest = IngestRepository(holder)
        inbox = InboxRepository(holder, MediaDirectory(context))
    }

    @After
    fun tearDown(): Unit = runBlocking {
        holder.closeAndDeleteFiles()
        wipe()
    }

    private fun wipe() {
        File(context.filesDir, "keys").deleteRecursively()
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(context.getDatabasePath("quietinbox.vault").path + suffix).delete()
    }

    /** What the coordinator does with one notification. */
    private suspend fun post(shape: NotificationShape, at: Long, app: String = APP) {
        val snapshot = Fixtures.snapshot(shape, packageName = app, eventId = "e${++events}", observedAt = at)
        val batch = StandardParser().parse(snapshot)
        val id = if (batch.messages.isEmpty()) null else IdentityResolver().resolve(snapshot, batch)
        val reconciled = id?.let { Reconciler().reconcile(snapshot.notificationKey, batch.messages, ingest.checkpoint(it.streamKey), { null }, snapshot.postedAtEpochMs) }
        ingest.commit(snapshot, batch, id, reconciled, "gen", null, mediaAllowed = false)
    }

    private fun chat(name: String, vararg texts: String) = Fixtures.messaging(conversationTitle = name, tag = name) {
        texts.forEachIndexed { i, text -> message(name, text, T0 + i) }
    }

    private fun summary(count: Int?) = Fixtures.summary("App", if (count == null) null else "$count new messages")

    /** The inbox and the Activity page, which have to say the same. */
    private suspend fun losses(): Int {
        val shown = inbox.observeCounts(now = T0).first().summaries
        AnalyticsRepository(holder).summaryCountBetween(0, Long.MAX_VALUE) shouldBe shown
        HealthRepository(holder).summaryCountSince(0) shouldBe shown
        return shown
    }

    @Test
    fun twoChatsAndTheirSummaryAreNoLossInWhicheverOrderTheyCome(): Unit = runBlocking {
        // First the chats, then the summary.
        post(chat("Mia", "a"), T0)
        post(chat("Leo", "b"), T0 + 20)
        post(summary(2), T0 + 40)
        losses() shouldBe 0
        // Ten minutes later the summary comes first.
        post(summary(3), T0 + 10 * MINUTE)
        post(chat("Mia", "a", "c"), T0 + 10 * MINUTE + 30)
        losses() shouldBe 0
        // Between the two chats.
        post(chat("Mia", "a", "c", "d"), T0 + 20 * MINUTE)
        post(summary(5), T0 + 20 * MINUTE + 10)
        post(chat("Leo", "b", "e"), T0 + 20 * MINUTE + 20)
        losses() shouldBe 0
        holder.db().healthDao().summaryRows() shouldBe 1
    }

    @Test
    fun aSummaryAloneIsOneLossHoweverOftenItIsPosted(): Unit = runBlocking {
        post(summary(1), T0)
        losses() shouldBe 1
        post(summary(1), T0 + MINUTE)
        post(summary(4), T0 + 30 * MINUTE)
        losses() shouldBe 1
        // A chat read much later says nothing about it, and neither does another app's.
        post(chat("Mia", "a"), T0 + 60 * MINUTE)
        post(chat("Zed", "z"), T0 + 10, app = KnownSources.TELEGRAM)
        losses() shouldBe 1
    }

    @Test
    fun aSummaryPostedAgainWithoutItsChatsIsALossOnlyWhenItsNumberGrew(): Unit = runBlocking {
        post(chat("Mia", "a"), T0)
        post(summary(3), T0 + 10)
        // One chat was dismissed: Android has the app post the summary again.
        post(summary(2), T0 + 30 * MINUTE)
        post(summary(null), T0 + 31 * MINUTE)
        losses() shouldBe 0
        post(chat("Mia", "a", "b"), T0 + 40 * MINUTE)
        post(summary(3), T0 + 40 * MINUTE + 10)
        post(summary(7), T0 + 50 * MINUTE)
        losses() shouldBe 1
    }

    /** After a reconnect every chat that is still in the shade is read again and holds nothing new. */
    @Test
    fun aChatThatHoldsNothingNewExplainsItsSummaryToo(): Unit = runBlocking {
        post(chat("Mia", "a"), T0)
        post(chat("Mia", "a"), T0 + 60 * MINUTE)
        post(summary(1), T0 + 60 * MINUTE + 10)
        losses() shouldBe 0
    }

    @Test
    fun deletingTheChatDoesNotTurnItsSummaryIntoALoss(): Unit = runBlocking {
        post(chat("Mia", "a"), T0)
        post(summary(1), T0 + 10)
        val id = inbox.observeConversations(archived = false, packages = emptySet()).first().single().id
        inbox.deleteConversation(id, T0 + 20, 1_000)
        losses() shouldBe 0
    }

    @Test
    fun aBareCountIsALossAlsoBesideASavedMessage(): Unit = runBlocking {
        post(chat("Mia", "a"), T0)
        post(Fixtures.base("App", "3 new messages", tag = "count"), T0 + 10)
        losses() shouldBe 1
    }

    @Test
    fun rowsOfOlderReleasesAreNotCounted(): Unit = runBlocking {
        repeat(5) { holder.db().healthDao().insertSummary(SummaryObservationEntity(packageName = APP, observedAtEpochMs = T0 + it, messageCount = 2, conversationCount = null, eventId = "6f1c3d0e-$it")) }
        losses() shouldBe 0
    }

    private suspend fun dev.quietinbox.platform.storage.db.HealthDao.summaryRows(): Int =
        holder.db().openHelper.readableDatabase.query("SELECT COUNT(*) FROM summary_observation").use { it.moveToFirst(); it.getInt(0) }

    private companion object {
        const val T0 = 1_700_000_000_000L
        const val MINUTE = 60_000L
        const val APP = "com.example.chat"
    }
}
