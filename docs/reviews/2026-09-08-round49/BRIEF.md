# Round 49 review — empty-conversation sweep, inbox expiry, backup repair/abort

Uncommitted diff on `main@3444d9b`. Do not edit product code or git. Write only your report file.

## Verdict language
Start with one of: `APPROVE` / `APPROVE WITH NITS` / `REQUEST CHANGES`.
Cite file:line. Strictest finding wins. Issue #33 stays open; do not ask to close it.

## Acceptance criteria (must hold)
1. Empty-conversation cleanup never cascade-deletes a remaining message: not when the only leftover is unexpired `AMBIGUOUS_REPEAT`, not when a copy is committed after the empty-id scan and before delete. Truly empty old conversations may still be removed. Adding `ambiguousCount = 0` to the scan is not enough.
2. After expiry, inbox must not show that copy's preview/sender; visible counts/unviewed follow currently visible copies. Fresh query after expiry, and clock crossing with **no DB write** (Room freezes query args).
3. Second complete import attaches healthy LOCAL_COPY to an existing FAILED message (decrypts, no duplicate row). Healthy attach left alone. `DISABLED_BY_USER` not overridden. Incomplete repair counts on existing partial-media warning (`mediaNotRestored`).
4. Stuck export dest-copy must not pin exclusive maintenance. Cancelling one import must not close another stream. In-progress import (staging/apply) can abort; late apply must not land. Not a `withTimeout` around exclusive.

## What landed
- `ConversationDao.deleteEmptyOlderThan` / `deleteIfEmptyAndOlderThan`: `NOT EXISTS (SELECT 1 FROM message …)` at delete time. Sweep uses the set delete.
- Inbox: `observeInboxAt` recomputes preview/counts at `:now`; `InboxRepository.visibilityNow()` + `tickVisibility` so a Flow can move `now` without a write. `unviewedCount` takes `now`.
- Restore merge: existing-row branch can attach prepared media unless `DISABLED_BY_USER` or healthy `LOCAL_COPY`; `writeMedia` test seam.
- Export: snapshot under `maintenance.work`, dest copy on `exportWrites` with per-token `OutputStream`. Import: per-token `InputStream` map (no shared `currentImportStream`). `BackupService.abort()` bumps seq and closes this op's streams. Settings abort button only while `backupInProgress`.

## Tests already green on emulator-5556
DeletionGraphTest 10/10, BackupRoundTripTest 4/4, BackupHangTest 8/8.
`./gradlew test :app:assembleDebug :app:lintDebug` green. No INTERNET.

## Hunt specifically
- Does `emptyOlderThan` (still `messageCount = 0`) remain a production footgun, or is it test-only now?
- Does `observeConversation` still serve a stale cached preview on the thread header?
- Can abort during apply miss the token check and commit?
- Can cancel of import A still close import B's stream (map races)?
- Does dest-copy hang still register a worker exclusive must join?
- Does `visibilityNow` delay-loop leak or freeze `now` the way Room does?
- Repair: first-import FAILED with no blob vs FAILED with a blob row; duplicate blob rows.
- Settings abort vs delete-everything busy.
