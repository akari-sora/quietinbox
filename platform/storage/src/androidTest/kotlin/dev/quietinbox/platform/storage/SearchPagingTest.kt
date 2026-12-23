package dev.quietinbox.platform.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.identity.IdentityResolver
import dev.quietinbox.core.model.KnownSources
import dev.quietinbox.core.model.NotificationSnapshot
import dev.quietinbox.core.model.SearchNormalizer
import dev.quietinbox.core.parser.StandardParser
import dev.quietinbox.core.reconcile.Reconciler
import dev.quietinbox.core.testing.Fixtures
import dev.quietinbox.platform.crypto.KeyMaterial
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.db.SearchTokenEntity
import dev.quietinbox.platform.storage.db.VaultMaintenance
import dev.quietinbox.platform.storage.db.VaultState
import dev.quietinbox.platform.storage.repo.CommitOutcome
import dev.quietinbox.platform.storage.repo.InboxRepository
import dev.quietinbox.platform.storage.repo.IngestRepository
import dev.quietinbox.platform.storage.repo.SearchIndexUpgrade
import dev.quietinbox.platform.storage.repo.SearchRepository
import dev.quietinbox.platform.storage.retention.MediaDirectory
import dev.quietinbox.platform.storage.settings.SettingsRepository
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * QI-SEARCH-011 and QI-DEDUP-009 on a real vault: a run of false-positive candidates cannot hide
 * a true hit or under-fill a page, and a deletion token does not swallow a later post with the
 * same text.
 */
@RunWith(AndroidJUnit4::class)
class SearchPagingTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var holder: DatabaseHolder
    private lateinit var ingest: IngestRepository
    private lateinit var inbox: InboxRepository
    private lateinit var search: SearchRepository
    private val parser = StandardParser()
    private val identity = IdentityResolver()
    private val reconciler = Reconciler()

    @Before
    fun setUp() {
        wipe()
        holder = DatabaseHolder(context, KeyMaterial(context))
        ingest = IngestRepository(holder)
        inbox = InboxRepository(holder, MediaDirectory(context))
        search = SearchRepository(holder)
    }

    @After
    fun tearDown() = runBlocking {
        holder.closeAndDeleteFiles()
        wipe()
    }

    private fun wipe() {
        File(context.filesDir, "keys").deleteRecursively()
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(context.getDatabasePath("quietinbox.vault").path + suffix).delete()
    }

    private suspend fun ready() = withTimeout(20_000) { holder.state.filterIsInstance<VaultState.Ready>().first() }

    /** Commits one BigText notification with no checkpoint (every item is decided as New). */
    private suspend fun commit(snapshot: NotificationSnapshot): CommitOutcome {
        ingest.journal(snapshot, "gen", 60_000) shouldBe true
        val batch = parser.parse(snapshot)
        val id = identity.resolve(snapshot, batch)
        val r = reconciler.reconcile(snapshot.notificationKey, batch.messages, null, lookupById = { null }, postedAtEpochMs = snapshot.postedAtEpochMs)
        return ingest.commit(snapshot, batch, id, r, "gen", null, mediaAllowed = false)
    }

    @Test
    fun aRunOfFalsePositiveCandidatesNeitherHidesATrueHitNorUnderFillsThePage() = runBlocking {
        ready()
        // The one true hit is the oldest row.
        commit(Fixtures.snapshot(Fixtures.bigText("Zed", "say hello world today", tag = "true"), packageName = KnownSources.TELEGRAM, eventId = "true", observedAt = 1_700_000_000_000L))
        // 250 newer rows contain every query token ("hel", "ell", "llo", "wor", "orl", "rld") but not the substring.
        for (i in 1..250) {
            commit(Fixtures.snapshot(Fixtures.bigText("Zed", "world hello", tag = "fp-$i"), packageName = KnownSources.TELEGRAM, eventId = "fp-$i", observedAt = 1_700_000_000_000L + i * 1_000L))
        }
        // The old single-page query returned the first 100 candidates (all false positives) and no hit.
        val page = search.searchPage("hello world", limit = 100)
        page.hits.map { it.message.body } shouldBe listOf("say hello world today")
        page.next.shouldBeNull()
        search.search("hello world", limit = 100) shouldHaveSize 1

        // Pages of verified hits stay full while candidates remain, and the cursor resumes without overlap.
        val first = search.searchPage("world hello", limit = 100)
        first.hits shouldHaveSize 100
        val second = search.searchPage("world hello", limit = 100, cursor = first.next)
        second.hits shouldHaveSize 100
        val third = search.searchPage("world hello", limit = 100, cursor = second.next)
        third.hits shouldHaveSize 50
        third.next.shouldBeNull()
        (first.hits + second.hits + third.hits).map { it.message.id }.toSet() shouldHaveSize 250
        // JUnit 4 needs a void method: runBlocking must not return the last matcher's value.
        Unit
    }

    /**
     * Messages stored by an older version carry the tokens of the old tokeniser, which broke Thai
     * and Hindi words at every vowel sign. The upgrade writes them again, once, and leaves the rest.
     */
    @Test
    fun messagesIndexedByAnOlderVersionBecomeSearchableAfterTheUpgrade() = runBlocking {
        val db = ready().db
        commit(Fixtures.snapshot(Fixtures.bigText("Mali", "วันนี้ประชุมกี่โมง", tag = "th"), packageName = KnownSources.TELEGRAM, eventId = "th", observedAt = 1_700_000_000_000L))
        commit(Fixtures.snapshot(Fixtures.bigText("Zed", "plain text", tag = "en"), packageName = KnownSources.TELEGRAM, eventId = "en", observedAt = 1_700_000_001_000L))
        val thai = search.search("ประชุม").single().message.id
        // What 0.1.5 stored: the letter runs between the vowel signs.
        db.searchDao().deleteForMessage(thai)
        db.searchDao().insertTokens(listOf("ว", "นน", "ประช", "ประ", "ระช", "มก", "โมง").map { SearchTokenEntity(it, thai) })
        search.search("ประชุม") shouldHaveSize 0

        val settings = SettingsRepository(context)
        settings.clearAll()
        val upgrade = SearchIndexUpgrade(holder, settings, VaultMaintenance())
        upgrade.runIfNeeded() shouldBe 1
        search.search("ประชุม").map { it.message.id } shouldBe listOf(thai)
        search.search("plain") shouldHaveSize 1
        upgrade.runIfNeeded() shouldBe 0
        settings.clearAll()
    }

    /** The listener keeps the process alive for weeks, so "at the next start of the app" is no answer. */
    @Test
    fun anUpgradeThatARestoreInterruptedIsTriedAgainInTheSameProcess(): Unit = runBlocking {
        val db = ready().db
        commit(Fixtures.snapshot(Fixtures.bigText("Mali", "วันนี้ประชุมกี่โมง", tag = "th"), packageName = KnownSources.TELEGRAM, eventId = "th", observedAt = 1_700_000_000_000L))
        val thai = search.search("ประชุม").single().message.id
        db.searchDao().deleteForMessage(thai)
        val settings = SettingsRepository(context)
        settings.clearAll()
        val maintenance = VaultMaintenance()
        val upgrade = SearchIndexUpgrade(holder, settings, maintenance).apply { retryAfterMs = 200 }

        maintenance.exclusive {
            upgrade.start()
            delay(100)
        }
        withTimeout(10_000) { while (settings.searchIndexVersion() < SearchNormalizer.INDEX_VERSION) delay(50) }
        search.search("ประชุม").map { it.message.id } shouldBe listOf(thai)
        settings.clearAll()
    }

    @Test
    fun aSearchCanBeLimitedToOneConversationAndToDates() = runBlocking {
        ready()
        for ((i, name) in listOf("Ana", "Ben", "Ana").withIndex()) {
            commit(Fixtures.snapshot(Fixtures.bigText(name, "dinner plan $i", tag = "$name-$i"), packageName = KnownSources.TELEGRAM, eventId = "e$i", observedAt = 1_700_000_000_000L + i * 86_400_000L))
        }
        val all = search.searchPage("dinner").hits
        all shouldHaveSize 3
        val ana = all.first { it.conversationTitle == "Ana" }.message.conversationId
        search.searchPage("dinner", conversationId = ana).hits.map { it.conversationTitle }.toSet() shouldBe setOf("Ana")
        val middle = all[1].message.sortKey
        search.searchPage("dinner", fromMs = middle, toMs = middle).hits.map { it.message.body } shouldBe listOf("dinner plan 1")
        Unit
    }

    @Test
    fun aDeletionTokenSuppressesAReplayOfTheSamePostButNotALaterPostWithTheSameText() = runBlocking {
        ready()
        val posted = 1_700_000_000_000L
        val original = Fixtures.snapshot(Fixtures.bigText("Alice", "好", tag = "s1"), packageName = KnownSources.TELEGRAM, eventId = "d1", observedAt = posted + 50, postedAt = posted)
        val out = commit(original)
        out.newMessageIds shouldHaveSize 1
        inbox.deleteMessages(out.newMessageIds, posted + 1_000, 30L * 86_400_000)

        // Replay of the same post (checkpoint lost): suppressed.
        val replay = commit(original.copy(eventId = "d2", observedAtEpochMs = posted + 2_000))
        replay.suppressedCount shouldBe 1
        replay.newMessageIds shouldHaveSize 0

        // A later post with the same text from the same chat: a new message, stored.
        val later = Fixtures.snapshot(Fixtures.bigText("Alice", "好", tag = "s1"), packageName = KnownSources.TELEGRAM, eventId = "d3", observedAt = posted + 60_050, postedAt = posted + 60_000)
        val stored = commit(later)
        stored.suppressedCount shouldBe 0
        stored.newMessageIds shouldHaveSize 1
        Unit
    }
}
