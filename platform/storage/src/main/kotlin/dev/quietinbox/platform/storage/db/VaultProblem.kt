package dev.quietinbox.platform.storage.db

import dev.quietinbox.platform.crypto.KeyFailure
import kotlinx.coroutines.delay

/** Why the vault is closed, as far as it changes what the user can do about it. */
enum class VaultProblem {
    /** The phone no longer accepts the key. Nothing brings it back. */
    KEY_INVALID,

    /** The key file does not authenticate. */
    KEY_UNREADABLE,

    /** The key store did not answer. Android documents some of its errors as passing. */
    KEY_STORE_UNAVAILABLE,

    /** The key is there and the file did not open: a full disk, a failed upgrade, an I/O error. */
    NOT_OPENED,

    /** The file does not fit the key, or is damaged. */
    NOT_A_DATABASE,
}

/** What [DatabaseHolder] writes in front of a failure that came from opening the file, not from the key. */
internal const val OPEN_FAILED = "open:"

val KeyFailure.problem: VaultProblem
    get() = when (this) {
        KeyFailure.Invalidated -> VaultProblem.KEY_INVALID
        KeyFailure.Tampered -> VaultProblem.KEY_UNREADABLE
        is KeyFailure.Unavailable -> when {
            !cause.startsWith(OPEN_FAILED) -> VaultProblem.KEY_STORE_UNAVAILABLE
            cause.endsWith("NotADatabaseException") -> VaultProblem.NOT_A_DATABASE
            else -> VaultProblem.NOT_OPENED
        }
    }

/** A failure that another try may not meet again. Without this one failed start stopped saving until somebody tapped Retry. */
val VaultState.mayPass: Boolean get() = this is VaultState.Locked && failure is KeyFailure.Unavailable

/** Four more tries within 75 seconds, and no timer after that: the next ones are the listener's and the daily sweep's. */
internal val RETRY_AFTER_MS = listOf(5_000L, 10_000L, 20_000L, 40_000L)

/** [open] at once, and once more ([again]) after each of the [waits] while what stopped it may pass. */
internal suspend fun openUntilReady(waits: List<Long>, again: (suspend () -> VaultState)? = null, open: suspend () -> VaultState) {
    var state = open()
    for (wait in waits) {
        if (!state.mayPass) return
        delay(wait)
        state = (again ?: open)()
    }
}
