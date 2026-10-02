# Local verification of the integration candidate — 2026-10-02

Branch `integration/gitlab-candidate-20260922` (Draft !7). Host: Apple Silicon Mac, macOS, Android
emulator 36.1.9 with Hypervisor.Framework. These are local emulator runs, **not** the GitLab
`instrumented-api29` / `instrumented-api35` jobs: no runner with the `kvm` tag exists, and the
project's runners were paused or stale on this date, so CI has still never executed those jobs.
Every instrumented run was bound with `ANDROID_SERIAL` to an emulator; no physical device was used.

## Commits

| SHA | What it is |
| --- | --- |
| `66c9cf5` | first full API 35 run (before the health assertion fix) |
| `1fb9bc6` | code for the API 29 run and the second full API 35 run; JVM/lint/assemble run |
| `04f6e5a` | TalkBack order fix in `SourceRow` (round 51 reviewer A); health module re-run in full, health lint and release assemble re-run |
| `e09fccd` | the visible labels become one merged node hidden from accessibility (round 52 Minor 1); health module re-run in full, health lint and release assemble re-run |

`04f6e5a` changes only `feature/health` (`HealthScreen.kt`, `SourceVerificationTagSemanticsTest.kt`).

## Devices

| AVD | Image | Serial |
| --- | --- | --- |
| `QuietInbox_API29` | `system-images;android-29;google_apis;arm64-v8a` (rev 13), pixel_6 profile | `emulator-5562` |
| `QuietInbox_API35` | `system-images;android-35;google_apis;arm64-v8a` (rev 9), pixel_6 profile | `emulator-5560` |

## Instrumented runs (the seven modules of the CI `instrumented` jobs)

```
ANDROID_SERIAL=<serial> ./gradlew --continue \
  :platform:storage:connectedDebugAndroidTest :platform:crypto:connectedDebugAndroidTest \
  :platform:backup:connectedDebugAndroidTest :platform:media:connectedDebugAndroidTest \
  :feature:conversation:connectedDebugAndroidTest :feature:health:connectedDebugAndroidTest \
  :feature:onboarding:connectedDebugAndroidTest
tools/check-instrumented.sh platform/storage platform/crypto platform/backup platform/media \
  feature/conversation feature/health feature/onboarding
```

| Run | SHA | storage | crypto | backup | media | conversation | health | onboarding | Total | Report gate |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| API 29 (`instrumented-api29/`) | `1fb9bc6` | 98/0 | 2/0 | 43/0 | 2/0 | 5/0 | 11/0 | 1/0 | **162 run, 0 failed** | exit 0 (`check-instrumented-api29.txt`) |
| API 35 second run (`instrumented-api35/`) | `1fb9bc6` | 98/0 | 2/0 | 43/0 | 2/0 | 5/0 | 11/0 | 1/0 | **162 run, 0 failed** | exit 0 (`check-instrumented-api35.txt`) |
| API 35 first run (`instrumented-api35-first-run-66c9cf5/`) | `66c9cf5` | 98/1 | 2/0 | 43/0 | 2/0 | 5/0 | 11/1 | 1/0 | 162 run, 2 failed | exit 1, fails closed on storage and health (`check-instrumented-api35-first-run-66c9cf5.txt`) |
| health only (`health-after-a11y-fix/`) | `04f6e5a` | — | — | — | — | — | 11/0 | — | 11 run, 0 failed | — |
| health only (`health-after-round52-fix/`) | `e09fccd` | — | — | — | — | — | 11/0 | — | 11 run, 0 failed | — |
| health only, API 29 (`health-api29-after-round52-fix/`) | `e09fccd` | — | — | — | — | — | 11/0 | — | 11 run, 0 failed | — |

The two failures of the first API 35 run:

- `DeletionGraphTest.automaticClockChecksHideExpiredCopiesAndHandleBackwardTime` —
  `TimeoutCancellationException: Timed out waiting for 5000 ms`. The host load average was above
  300 during that run (other projects' builds and emulators). Re-run alone three times on the same
  emulator and SHA: 3/3 passed. It passed in both later full runs. Recorded as a timing failure
  under load, not as fixed.
- `SourceVerificationTagSemanticsTest.aSourceRowOnANarrowPhoneShowsTheWholeTierLabel` — the test's
  own assertion was wrong: with `maxLines = 1` and an ellipsis the paragraph is laid out at the full
  constraint width, so `hasVisualOverflow` was true for a label that fits (diagnostic: layout width
  272 px, paragraph width 627 px, `isLineEllipsized(0) = false`). Fixed in `1fb9bc6` to
  `isLineEllipsized(0)`.

## Negative controls (`negative-controls/`, API 35)

| Directory | Change applied to `SourceRow`, then reverted | Result |
| --- | --- | --- |
| `health-old-row-layout/` | the candidate's original layout: adapter text and tier label in a `Row` inside `ListItem.supportingContent` | fails: "… contains 'Synthetic tests only' … is not displayed!" |
| `health-flowrow-in-supporting-slot/` | a `FlowRow` inside `supportingContent` | fails: "the tier label is cut short" |
| `health-row-without-state-description/` | `04f6e5a` without the row's `stateDescription` | fails: "the row announces the tier" |
| `health-labels-hidden-without-merging/` | the round-52 fix reverted to `04f6e5a`: `hideFromAccessibility()` on the `FlowRow` without `mergeDescendants` | fails: "HideFromAccessibility is defined" on the tier text node |

## Host and JVM gates (at `1fb9bc6`)

- `./gradlew test :app:assembleDebug :app:assembleRelease lintDebug`: BUILD SUCCESSFUL; JVM
  unit tests 348 run, 0 failures, 0 errors, 0 skipped (37 result files); lint clean in every module.
- `tools/check-permissions.sh app/build/outputs/apk/release/app-release-unsigned.apk`: no network
  permission.
- `python3 tools/check-strings.py`: 0 errors, 0 warnings.
- At `04f6e5a`: `:feature:health:lintDebug :feature:health:testDebugUnitTest :app:lintDebug
  :app:assembleRelease` passed; permission gate passed.

## Host tool suites on macOS (at `04f6e5a` plus the docs commit)

`python3 -m unittest discover -s tools/tests -p 'test_*.py'`: 77 run, OK, twice in a row. Before
`7b284fc` the same suite failed 11 lifecycle tests on this Mac with `[Errno 1] Operation not
permitted` (Darwin `killpg` on a zombie group leader). Two runs started within a minute of shutting
down a real emulator on port 5560 refused every candidate port ("occupied or leased") — the
supervisor's fail-closed path — and passed once the emulator had gone.

## Files

`SHA256SUMS` lists every file in this directory except itself and this manifest.

## Not covered here

- GitLab CI `instrumented-api29` / `instrumented-api35` on a Linux KVM runner.
- Real source apps (issue #18), physical devices, API 26 and API 36 instrumented runs.
