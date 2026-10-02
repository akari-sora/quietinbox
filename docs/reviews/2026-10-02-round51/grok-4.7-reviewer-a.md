Reviewer: Grok 4.7 (xhigh) subagent — reviewer A (correctness)

Verdict: **APPROVE WITH MINOR FIXES**

## Critical

None.

## Important

None.

## Minor

1. `feature/health/src/main/kotlin/dev/quietinbox/feature/health/HealthScreen.kt:433` — TalkBack now reaches the tier label after the four controls. `ListItem` merges its children, and the adapter line plus `SourceVerificationTag` sit in a sibling `FlowRow` under that row. Swipe order is name and actions, then the tier. Before, the label was `supportingContent`, so it was read with the name and before the trailing controls. The nodes are still in the tree (the new test finds the unmerged `Text`), so nothing is dropped. Fix: keep the full-width `FlowRow`, and put the same adapter and tier strings on the `ListItem` (headline `semantics` or `supportingContent` that does not compete with the trailing slot) so one merged announcement is name, tier, then actions. Mark the visible copies `clearAndSetSemantics {}` so they are not read twice.

## Checked and fine

- **`tools/ci-run-emulator.py:47` `signal_group` / `stop_group`.** On Linux an owned group gets success or `ProcessLookupError` (`ESRCH`). That path returns before the `PermissionError` handler, so teardown matches the old function: TERM, grace poll with signal 0, KILL, then `wait(1)`. Darwin `EPERM` waits at most 50ms, reaps a zombie (`returncode` is cached), and retries once. A second `PermissionError` is not caught, so a real `EPERM` still escapes. Every wait has a timeout; the grace loop is bounded by `time.monotonic()`, so this cannot hang. `stop_group` is only called from `call` (`:143`), the payload `finally` (`:272`), and emulator `cleanup` (`:287`), all on the same thread and only after that thread’s own `wait`/`poll`. `Popen.wait` returns the stored code once `returncode` is set, so the 50ms wait does not drop the payload status. The status is lost only if `stop_group` still raises out of a `finally` (persistent `EPERM` or `TimeoutExpired` on the final `wait(1)`), which is the old failure mode, not a new one.

- **Settings backup state.** `SettingsViewModel.kt:108` and `:122` set `busy` and `backupOperation` together; success, `BackupResult` failure, and `CancellationException` all clear both in one `update` before a cancellation is rethrown (`:113`, `:127`). `settledExport()` / `settledImport()` are not suspending. `abortBackup` (`:137`) calls `backup.abort()` and cancels only `backupJob`, so “Delete everything” (`:179`) is a different job. While `EXPORT` or `IMPORT` is set, that row is `BackupRunning` (spinner + Stop) and the other row’s button is `enabled = !busy` (`SettingsScreen.kt:261`, `:277`). A second export cannot be started from the UI: the running row no longer launches the picker. `busy && !backupInProgress` (`:264`) still shows `LoadingIndicator` on the export row for delete/demo (`backupOperation == null`). The delete row itself never had a spinner. `backupInProgress` (`SettingsViewModel.kt:45`) is `backupOperation != null`. `SettingsBackupAbortTest` only reads that getter while polling; `backupOperation` is a data-class property, so `StateFlow` still emits, and each terminal `update` sets the result and clears the operation together. The four tests are still valid.

- **Source row layout and test.** `ListItem` start padding and the gap after leading content are both 16dp, and the badge is 40dp, so `padding(start = 72.dp)` lines up with the headline. The column’s surface background fills the area under the row. `SourceBadge` (`Avatars.kt:131`) does not shadow `label`; `name = label ?: installedLabel`, so a passed display name is used on the first frame. `rememberAppLabel` can still recompose the badge, but the shown name does not change. `aSourceRowOnANarrowPhoneShowsTheWholeTierLabel` (`SourceVerificationTagSemanticsTest.kt:108`) would fail on the old layout: `QualityTag` is `maxLines = 1` with ellipsis (`Chips.kt:47`), the supporting slot beside four controls is far narrower than “Synthetic tests only”, and `hasVisualOverflow` is true when text is ellipsized. `assertIsDisplayed()` alone would still pass for a cut-but-visible label; the overflow assert is what fails. `useUnmergedTree = true` hits the `Text` node’s `GetTextLayoutResult`. At 360dp the new `FlowRow` wraps the tag onto a line wide enough that it does not ellipsize.

- **`7966a1c`.** `maxLines = 1` and `TextOverflow.Ellipsis` on the nav labels (`MainNavigation.kt:169`, `:185`) are safe at minSdk 26. Compose semantics keep the full string, so TalkBack still hears “Search” / “Settings” when the glyph is cut. In this Compose UI, `Hyphens.Auto` is hyphenation frequency `FULL` (2) on API 32 and below, and 4 on API 33+; `LineBreak` is applied only inside the `SDK_INT >= 33` branch (`StaticLayoutFactory23`). Neither path throws on API 26. CJK tile strings have no hyphenation patterns; phrase breaking is API 33+ only and does not affect the ellipsized nav labels.

- **`3590098`.** All five `strings.xml` catalogues at the merge match the candidate parent. Main’s only string edit was `about_source` pointing at `gitlab.com/aa22396584/quietinbox`, which the candidate already had, in all five languages. `tools/check-strings.py` rejects `github.com/aa22396584` and `github.com/ImL1s` and requires that GitLab host in `about_source`. No catalogue contains a dead owner GitHub URL, so the new rule and the merged copy agree.
