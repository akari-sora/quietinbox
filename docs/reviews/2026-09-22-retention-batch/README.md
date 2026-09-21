# Retention expired-batch atomicity — 2026-09-22

Refs GitLab issues #26 and #27. Follow-up to MR !3. The user delegated MR !7's CI/emulator/runner/evidence work to another agent; this change does not move any existing MR branch or change CI.

## Finding and minimal change

Baseline: `974401435e32ca0d856fdca7324a8a29c1bd7434`.
Product fix commit: `a35158942c3f5448eccca4e343730665492766d5`.
Host probe commit: `f21d92b291e72c821c4a46d7655439ac747b7998`.

`RetentionService.sweep` selected up to 500 expired IDs before opening the deletion transaction. A write committed between that SELECT and BEGIN could extend an expiry (or remove a row), yet retention still deleted/counts the old ID list. The media rows and files of a retimed copy were selected using that same stale list. This was an existing hazard, not introduced by the GitLab integration, and is not proof that a user's device lost data or that the current UI exposes retention extension.

Move `expiredIds` into the existing `withTransaction`. The transaction now returns both its selected/deleted count and owned filenames. Delete the files only after the transaction commits; stop on an empty batch. Preserve the 500-row bound, expiry predicate, projection rebuild, exception/cancellation propagation, seven-day empty-conversation grace, schema and permissions. No backup/replay/resolver rewrite.

## Evidence levels

| Verification | Outcome |
|---|---|
| Entire production Kotlin file compiled/executed with explicit host dependencies | 15 cases PASS, rc=0 |
| Same probe, only production file changed back to baseline | 4 of 15 cases FAIL, rc=1 |
| Supplemental SQLite SQL/order schedules | Four fixed-order schedules pass; original order fails three counterexamples |
| Probe called from another cwd using its default repository source path | PASS |
| Missing coroutines dependency | BLOCKED_ENV, rc=2 (not a false PASS) |
| Added `RetentionExpiredBatchTest` | Five real-vault cases written; NOT compiled or executed with the Android project toolchain here |
| Full Gradle build / Room / SQLCipher / emulator / remote CI | NOT_RUN in this environment |

Host environment: Java 21.0.11, kotlinc 1.9.0, Python 3. The repository's Gradle/AGP toolchain is different. No Android SDK/ADB/Gradle installation is available here, and direct GitLab clone fails DNS. Sources were read with the GitLab connector, reconstructed locally, and verified by full Git blob before execution. A host compile with doubles is not an Android build or a Room rollback test.

## Exact source identity

| File | Git blob |
|---|---|
| Original RetentionWorker.kt | `72f8b73ab7c36d71ae0bf3ae666cbdac9b6596c9` |
| Fixed RetentionWorker.kt | `94e96bad6207f1d1f14ee0ed5e3caff73f161b63` |
| Committed host probe.py | `fea432714aed49d5387b95e5bebf9f865edd1543` |
| RetentionExpiredBatchTest.kt | `dfd5f142859bfbc50ce7adf59120141aea633426` |

All four blobs were compared to GitLab tree responses. The host probe prints the SHA-256 and Git blob of the production file it actually compiles. The exact committed probe was run again after upload; no invented full SHA is used.

## Reproduce without Android

From this branch, with kotlinc, Java and Kotlin's coroutines JAR installed:

```sh
python3 tools/host/retention-batch/probe.py
# Expected rc=0, RESULT total=15 failed=0

scratch=$(mktemp -d)
git show 974401435e32ca0d856fdca7324a8a29c1bd7434:platform/storage/src/main/kotlin/dev/quietinbox/platform/storage/retention/RetentionWorker.kt > "$scratch/RetentionWorker.kt"
python3 tools/host/retention-batch/probe.py --source "$scratch/RetentionWorker.kt"
# Expected rc=1, RESULT total=15 failed=4; the test oracle is unchanged.
rm -rf "$scratch"

python3 tools/host/retention-batch/sqlite_probe.py
```

The host probe executes the actual `RetentionService.runOnce`. Its transaction/DAO implementations are explicit doubles, with an external write scheduled just before the next retention transaction. No alternate implementation of `sweep` is tested. It verifies transaction placement, row/media/file behavior, failure propagation and batching. The SQLite probe uses real separate SQLite connections and a minimal schema; it is not the Room implementation.

Cases cover empty batches, SELECT ownership, expired media deletion after commit, null/live/equal-cutoff retention, expiry extension, indefinite retention, already-deleted rows, selection/media/delete/projection failures, cancellation, 1,001 expired rows in 500/500/1 pages, repeated runs and maintenance refusal.

## Real-vault coverage added

`platform/storage/src/androidTest/kotlin/dev/quietinbox/platform/storage/RetentionExpiredBatchTest.kt` uses the existing SQLCipher test setup and the real RetentionService, with synthetic messages/files only:

1. Expired media removed; live and indefinite copies retained; projection rebuilt.
2. A retimed copy and its media survive the next sweep.
3. A real SQL trigger makes projection UPDATE fail; rows and files must remain unchanged after rollback.
4. Overlapping sweeps count a single expired message once.
5. 501 expired rows drain across batches and report the exact count.

The overlapping test does not claim a deterministic adverse schedule. The host before-BEGIN schedules are the deterministic negative controls. These Android tests are in the existing storage instrumentation source set, so no CI job/module list change is needed. They remain unexecuted here, not marked PASS.

For an already-authorized isolated emulator only, the scoped project command is:

```sh
ANDROID_SERIAL=<verified-isolated-emulator> ./gradlew :platform:storage:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.quietinbox.platform.storage.RetentionExpiredBatchTest
```

No USB device, runner, main, MR !7, signing key or release was touched. This is a Draft implementation and host-verification delivery, not merge approval. Original issues stay open.

## File checksums

- `host-green.log`: `9e31733f088400aea7b7623efbd5ffdd54a6c411804f33199d104694ba8eef20`
- `host-red.log`: `0942fccae51358665b424ee244df51dc4159777e9232e9e4938910c7545bac6a`
- Fixed production file: `525d1f0e9a09e0dc558c60a7c465cba63804e4e566340462f52e008feff5b6a0`
- Host probe: `f801a360a7ba0cbf81fc601b8a8ba2d099cf5c51520e9eb4eb887ee0c81d15ea`
- Android test source: `6445908581aebd36e1d23260e8a66136ad0cd9ce331090256d9f8c9e6412266b`

References for transaction semantics: https://www.sqlite.org/isolation.html and https://developer.android.com/reference/kotlin/androidx/room/package-summary .
