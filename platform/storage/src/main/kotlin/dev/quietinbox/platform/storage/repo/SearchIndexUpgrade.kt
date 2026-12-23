package dev.quietinbox.platform.storage.repo

import androidx.room.withTransaction
import dev.quietinbox.core.model.SearchNormalizer
import dev.quietinbox.platform.storage.db.DatabaseHolder
import dev.quietinbox.platform.storage.db.SearchTokenEntity
import dev.quietinbox.platform.storage.db.VaultMaintenance
import dev.quietinbox.platform.storage.db.VaultState
import dev.quietinbox.platform.storage.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Writes the search tokens of stored messages again after an update changed how text is split into
 * tokens ([SearchNormalizer.INDEX_VERSION]). Until a message is reached it is still found the old
 * way, so nothing blocks on this and nothing is lost when it is interrupted.
 *
 * Not a Room migration: the table is unchanged, and re-reading every body inside `onUpgrade` would
 * keep the vault — and with it capture — closed for as long as it takes.
 */
@Singleton
class SearchIndexUpgrade @Inject constructor(
    private val holder: DatabaseHolder,
    private val settings: SettingsRepository,
    private val maintenance: VaultMaintenance,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Runs once the vault is open. A failure waits for the next start of the app. */
    fun start() {
        scope.launch {
            holder.state.filterIsInstance<VaultState.Ready>().first()
            try {
                runIfNeeded()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The old tokens are still there and still work for what they always covered.
            }
        }
    }

    /** Returns the messages written again, 0 when the index is current, null when maintenance refused it. */
    suspend fun runIfNeeded(): Int? {
        if (settings.searchIndexVersion() >= SearchNormalizer.INDEX_VERSION) return 0
        return maintenance.work {
            val db = holder.db()
            var cursor = settings.searchIndexCursor()
            var written = 0
            while (true) {
                // Bodies are read in the transaction that replaces their tokens: an edit committed
                // in between would otherwise get the tokens of the text it replaced.
                val last = db.withTransaction {
                    val page = db.messageDao().bodiesAfter(cursor, PAGE)
                    for (row in page) {
                        if (row.body.all { it.code < 0x80 }) continue // plain ASCII splits as it always did
                        db.searchDao().deleteForMessage(row.id)
                        db.searchDao().insertTokens(SearchNormalizer.tokens(SearchNormalizer.normalize(row.body)).map { SearchTokenEntity(it, row.id) })
                        written++
                    }
                    page.lastOrNull()?.id
                } ?: break
                cursor = last
                settings.setSearchIndexCursor(cursor)
            }
            settings.setSearchIndexVersion(SearchNormalizer.INDEX_VERSION)
            written
        }
    }

    private companion object {
        const val PAGE = 200
    }
}
