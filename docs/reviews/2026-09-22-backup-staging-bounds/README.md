# Backup staging input bounds — 2026-09-22

Refs GitLab #26. Follow-up to !3, independent of !8 retention and the other agent's !7 CI/emulator/runner work. No existing MR branch, CI file, schema, format version, dependency version, BackupService transaction or permission is changed.

## Identity

- Baseline: `974401435e32ca0d856fdca7324a8a29c1bd7434`.
- Product/test commit: `0ffe86d9d9ecd6fed909275c086a9737e490b5fb`.
- Host probe commit: `b89e607d235ffe9d191dc1e9c06e0b0e208d426b`.
- Original BackupStager Git blob: `fa51d99cc877e30143f68e43281e317ceac523ac`.
- Fixed BackupStager Git blob: `1c831cd02b3e0a4237bfee34b94d7e45b87ca645`.
- Fixed BackupStager SHA256: `c55fd1a6f6044baa598093ae5a08ea924f0fdc0f8e25004facb7fbd828a31584`.
- Host probe blob: `acffa6767400b81d260e6ad7656da5b063e5e59c`.
- BackupRecords (comments only) blob: `158f01261c42a67f22e65ab1ea9ff126c80ba8f6`.
- Adjusted BackupStagerTest blob: `49c6f72d139f40fedccbd7fb2592de1178222185`.
- New BackupStagingBoundsTest blob: `95305bf7a9769e99a3cab5e6e954da847ff878e0`.

The five uploaded source/probe blobs were independently compared to the local bytes. The probe prints the actual production source SHA256 and Git blob before compiling it. Source content did not change between the successful run and upload.

## Two confirmed input-bound gaps

1. Every Media record was exempt from the aggregate text budget, not just its base64 payload. Large mimeType values and many empty-payload media records could exceed the text budget while consuming little or none of the media-byte budget.
2. The line reader discarded every raw CR. This could alter a malformed record into a different accepted record, hide a trailing CR after End, and let an arbitrarily long CR-only input evade the line-length counter. A bounded host reader watchdog exposed the unchecked reads; the test did not allocate a huge file or exhaust memory.

This concerns decrypted staging input. It does not demonstrate an AEAD authentication bypass, remote unauthenticated access, actual OOM, or damage to a user's vault. A blocking underlying Reader can still require the existing provider/operation timeout; rejecting CR padding is not a claim to interrupt all blocking I/O.

## Minimal correction

- Charge serialized line characters minus the decoded base64 string length to the text budget. Base64 retains its separate media-byte accounting. JSON envelope, media metadata and extra serialized fields therefore cannot be free padding.
- Keep the existing numerical limits. The text bound is not an exact total heap-byte cap; Kotlin objects and the base64 representation have additional overhead.
- Accept LF and CRLF delimiters and preserve the existing final-record-at-EOF behavior. Reject a CR not followed by LF with `BAD_HEADER / record line ending`. Never silently delete it.
- Check the line length before appending the excess character. Exact-limit LF and CRLF remain accepted. Proper JSON-escaped carriage returns remain valid payload data.
- The existing media-payload positive test now includes media metadata in its text budget. It still proves that base64 payload characters do not consume the text budget. The no-end fixture still asserts the same TRUNCATED result.

NDJSON specifies LF or CRLF record delimiters and no raw CR within a JSON text: https://github.com/ndjson/ndjson-spec#3-functional-specification . This change does not modify the encryption/container format or serialized field definitions.

## What actually ran

Environment: kotlinc 1.9.0 / OpenJDK 21.0.11 / Python 3. No Android SDK, adb or Gradle executable was available; a public Maven dependency request failed DNS. No dependencies, images or private credentials were downloaded.

| Layer | Result |
|---|---|
| Full production BackupStager.kt + explicit Json/record/platform doubles | 31 host cases, 0 failures, rc=0 |
| Same fixed oracle, only production file replaced with baseline | 31 cases, 7 contract failures, rc=1 |
| Repeat exact committed probe from another cwd | Same 31/0 result and identical output |
| Repeat baseline negative control after upload | Same 7 failures and identical output |
| Kotlin test source syntax/type checking against explicit dependency stubs | rc=0; NOT a project build or executed Kotest tests |
| Real kotlinx.serialization / project Kotest / Gradle / Android / SQLCipher / AEAD | NOT_RUN here |

The Json double is an exact-line-to-record lookup. It does not parse JSON and is never presented as real serializer validation. The actual line-reading loop, character accounting, header/count checks, lists and exception propagation are compiled from the production file unchanged. The host fixtures are not real encrypted backups.

Of the seven baseline failures, three concern media-metadata accounting; the CR cases cover changed record content, trailing CR, unbounded padding reads, and explicit framing-error classification. They are not seven independent product vulnerabilities. The bare-CR separator case already fails later in the baseline double, but with the wrong framing classification; it is not counted as a false-success case.

## Reproduce host evidence

```sh
python3 tools/host/backup-staging/probe.py
# rc=0; RESULT total=31 failed=0

scratch=$(mktemp -d)
git show 974401435e32ca0d856fdca7324a8a29c1bd7434:platform/backup/src/main/kotlin/dev/quietinbox/platform/backup/BackupStager.kt > "$scratch/BackupStager.kt"
python3 tools/host/backup-staging/probe.py --source "$scratch/BackupStager.kt"
# rc=1; RESULT total=31 failed=7; the probe/oracle is unchanged.
rm -rf "$scratch"
```

Raw log SHA256:
- `host-green.log`: `9df4acb9700693a5f16ed958c282d96436fab7aaebefd2b42b2ac410849e4dda`
- `host-red.log`: `e52dfc780432a486ea69e364d0b7a9d2d2e4a8b805d8273ae36da4e03b17a744`

## Real-serializer tests added, not claimed as executed

The existing `BackupStagerTest` has 21 test definitions. New `BackupStagingBoundsTest` adds 10 definitions with actual `BackupRecord.serializer()` and the production Json configuration:

- Empty-payload media metadata, cumulative metadata, exact metadata/media byte boundary.
- Raw embedded CR rejection versus correctly escaped JSON CR preservation.
- Standalone CR after End, bounded CR-only reader.
- Exact line-bound LF/CRLF, final EOF, and IOException identity during lookahead.

These tests are in the existing `platform:backup` JVM source set; no CI-list edit is required. The 21+10 definitions are not the host probe's separate 31-case execution, despite the coincident total. The project command is:

```sh
./gradlew --no-daemon --console=plain :platform:backup:testDebugUnitTest --tests 'dev.quietinbox.platform.backup.BackupStagerTest' --tests 'dev.quietinbox.platform.backup.BackupStagingBoundsTest' --rerun-tasks
```

Then run the affected backup suite/build and, on an already-authorized isolated emulator, relevant backup rejection/round-trip instrumentation. Do not use a real user's backup or USB device. Retain API29/35 environment blockers rather than substituting host fixtures.

## Handoff

Keep this follow-up and !8 separate from !7's ongoing CI fixes. Once its owner is ready, integrate only the scoped commits in an isolated worktree, resolve any real conflicts, and execute the real project suites. Do not rewrite BackupService, merge/close MRs, force-push, publish a release or modify runner protection. Historical evidence must not be relabeled as a new integration run.
