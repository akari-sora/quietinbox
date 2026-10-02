Reviewer: Grok 4.7 (xhigh) subagent — round 52 mini re-review

Verdict: **APPROVE WITH MINOR FIXES**

## Critical

None.

## Important

None.

## Minor

1. `feature/health/src/main/kotlin/dev/quietinbox/feature/health/HealthScreen.kt:448` — `hideFromAccessibility()` is on the `FlowRow` only. In Compose UI 1.12, `SemanticsOwnerKt.isHidden` is true only when that node’s own config contains `HideFromAccessibility` (or `InvisibleToUser`). `SemanticsNode.getChildren` drops descendants only when `isClearingSemantics` (`clearAndSetSemantics`). The accessibility-node walk ignores only `isAccessibilityIgnoredLink`, then adds each `replacedChildren` entry that is in that map. The adapter `Text` and the `Text` inside `QualityTag` (`Chips.kt:47`, used by `SourceVerificationTag`) are separate important, `visibleToUser` nodes, so TalkBack still reaches the tier after the four controls, and also hears it in the row `stateDescription` (`HealthScreen.kt:421`). `SourceVerificationTagSemanticsTest.kt:118` only checks that `StateDescription` contains the tier, so `health-after-a11y-fix` (11/0) stays green. Fix: `semantics(mergeDescendants = true) { hideFromAccessibility() }` on that `FlowRow` (merged text is then one hidden node; `useUnmergedTree` still sees the `Text` for `isLineEllipsized`). Assert the merged tier node’s config contains `HideFromAccessibility`, so a non-merging parent hide fails.

## Checked and fine

- **Reviewer A, Minor 1 (TalkBack order).** Half done. The merged “WhatsApp” node carries the tier: `health-row-without-state-description` fails with “the row announces the tier”, and the API 35 health re-run at `04f6e5a` is 11/0 (`PolicyFailureDialogTest` 6, `SourceVerificationTagSemanticsTest` 5). The second reading remains (Minor 1 above).
- **Reviewer B, Important 1 (SCOPE release path).** Resolved. `docs/SCOPE.md:37` and `docs/zh-Hant/SCOPE.md:35` name free GitLab Releases; `release.yml` is past tense, then “can no longer run” / “無法再執行”, and a GitLab release is made by hand. The signing bullet (`docs/SCOPE.md:44`, `docs/zh-Hant/SCOPE.md:42`) says the maintainer signs outside the repo and there is no CI release job. en and zh-Hant match.
- **Reviewer B, Minor 1 (“stages”).** Resolved. `docs/RELEASE.md:22` says “Jobs:”; `docs/zh-Hant/RELEASE.md:22` says “job：”. The names are the `.gitlab-ci.yml` jobs `host-gate`, `jvm-tests`, `assemble`, `instrumented-api29`, `instrumented-api35` (tag `kvm`). Both files say there is no release job.
- **Reviewer B, Minor 2 (CHANGELOG / TEST_MATRIX).** Resolved. `CHANGELOG.md` under `[Unreleased]` covers the narrow-row tier label, TalkBack-with-the-name, remove icon, `SourceBadge`, backup Stop on the running row only, and one-line nav labels. Both `TEST_MATRIX` files list `SourceVerificationTagSemanticsTest` (5), including `isLineEllipsized(0)` and the state-description check. Counts match the tree: `CaptureCoordinatorTest` 85, `SourceEvidenceTest` 22, `SearchNormalizerTest` 6, core JVM `test()` 102, `HealthViewModelTest` 9, `OnboardingViewModelTest` 7, `SearchViewModelTest` 13, `BackupStagerTest` 21, `BackupStagingBoundsTest` 10, `InboxVisibilityTest` 4, host `def test_` 37+34+6. Declared JVM tests are 348 in 37 classes (322 `test()` + 16 `@Test` + 10 `MediaReadTest` string specs), matching the manifest’s count.
- **Evidence XMLs** under `evidence/20261002-1fb9bc6/`. API 29 and API 35: storage 98, crypto 2, backup 43, media 2, conversation 5, health 11, onboarding 1, total 162, failures 0; both `check-instrumented-*.txt` files end `GATE_EXIT=0`. Storage 98 = the matrix’s 93 plus `RetentionExpiredBatchTest` 5 (`DeletionGraphTest` 17, `JournalLossTransactionTest` 50, `SourcePolicyTransactionTest` 13, and the other named classes). First API 35 run: 162 tests, 2 failures, `GATE_EXIT=1` — `DeletionGraphTest.automaticClockChecksHideExpiredCopiesAndHandleBackwardTime` (`TimeoutCancellationException` 5000 ms) and `aSourceRowOnANarrowPhoneShowsTheWholeTierLabel` (“the tier label is cut short”). Negative controls: old row fails `assertIsDisplayed`; supporting-slot `FlowRow` fails “the tier label is cut short”; missing `stateDescription` fails “the row announces the tier”. `SHA256SUMS`: 28 files, 0 mismatches.
- **`isLineEllipsized(0)`** replaces `hasVisualOverflow` at `SourceVerificationTagSemanticsTest.kt:116`. The other four methods in that class do not use `SourceRow`. `1fb9bc6` health XML is 5/0 for this class before the announcement assert existed; the announcement assert is only in the `04f6e5a` re-run.
