Reviewer: Grok 4.7 (xhigh) subagent — reviewer B (rules, docs, merge)

**Verdict: REQUEST CHANGES**

## Critical

None.

## Important

- `docs/SCOPE.md:37` and `docs/zh-Hant/SCOPE.md:35`, plus `docs/SCOPE.md:44` and `docs/zh-Hant/SCOPE.md:42`. `66c9cf5` rewrote the release story in `CLAUDE.md`, `docs/RELEASE.md`, and `docs/zh-Hant/RELEASE.md`: the free edition is a hand-made GitLab Release, `.gitlab-ci.yml` has no release job, and GitHub (`ImL1s/quietinbox`, `aa22396584/quietinbox`, `aa22396584`) returns 404 so `.github/workflows/release.yml` cannot run. SCOPE still names the free channel “GitHub Releases”, still ends the distribution row with “A tag → `release.yml` builds the signed APK”, and the not-done bullet still says `release.yml` builds the signed APK/AAB and cites `docs/RELEASE.md`. That is the procedure the new release doc says is dead. Historical 0.1.x GitHub/`workflow_dispatch` facts can stay labeled as history. Rewrite the present-tense channel and the tag/`release.yml` sentences (both languages) to match `docs/RELEASE.md`: hand-made GitLab release, Play via `gplay` on a maintainer machine.

## Minor

- `docs/RELEASE.md:22` and `docs/zh-Hant/RELEASE.md:22`. The paragraph calls `jvm-tests`, `instrumented-api29`, and `instrumented-api35` stages. In `.gitlab-ci.yml` the stages are `host-gate`, `test`, `assemble`, `instrumented`; `jvm-tests` is a job in `test`, and the two emulator jobs are in `instrumented`. The commands, runner tags, unsigned-APK permission gate, and “no release job” match the file. Say “jobs”.

- Docs lag for `34f2619`, `6d5dc28`, and `7966a1c`. This HEAD is not a tag, and the brief says a docs commit follows the device runs, so this does not block on its own. It would ship wrong if this commit were released without that commit. Write, in both languages where a twin exists:
  - `CHANGELOG.md:5` (`## [Unreleased]`): health source row keeps the full tier label on a narrow phone, drops the remove icon, and `SourceBadge` does not monogram a missing app from the package’s last segment; Settings shows progress and Stop only on the running export/import row and disables the other row’s action; navigation labels stay one line with an ellipsis and `StatTile` labels hyphenate.
  - `docs/TEST_MATRIX.md:26` and `docs/zh-Hant/TEST_MATRIX.md:26`: the Capture page row lists `HealthViewModelTest` (8) and `PolicyFailureDialogTest` (6) only. `SourceVerificationTagSemanticsTest` has five `@Test` methods, including new `aSourceRowOnANarrowPhoneShowsTheWholeTierLabel` (`feature/health/src/androidTest/kotlin/dev/quietinbox/feature/health/SourceVerificationTagSemanticsTest.kt:84`). The class was already absent at `76fb527`; this range should add it (five methods, narrow-phone overflow included).
  - `docs/SCOPE.md:28`: “Capture health page … Done” is still an accurate status. No new SCOPE feature claim for the layout fix.

## Checked and fine

- Merge `3590098`: result vs `^2` (main) is empty for `README.md`, `SECURITY.md`, `docs/zh-Hant/SECURITY.md`, and all five `fastlane/metadata/android/*/full_description.txt` (GitLab release wording; GitHub badges and the GitHub Releases download row dropped). Those GitHub URLs return 404. `CHANGELOG.md` keeps main’s About / `check-strings.py` entries and the candidate’s Fixed and Tests/CI entries. Both `TEST_MATRIX` files keep the candidate’s storage/backup counts and RS-02 protocols, and take main’s string-catalogue row. `check-strings.py` does reject owner GitHub URLs and requires `about_source` to name `gitlab.com/aa22396584/quietinbox`.
- `@Test` counts match the matrix: `BackupHangTest` 21, `BackupRoundTripTest` 4, `SettingsBackupAbortTest` 4 (en and zh-Hant).
- `66c9cf5` URLs: GitLab project, Codeberg mirror, Codeberg privacy policy, and the generic-package APK return 200 (`application/vnd.android.package-archive`, sha256 `c8185f20…` matches README). Releases permalink returns 302 to `v0.1.4` (200); release `released_at` is 2026-09-26, with that APK link plus Play. `iml1s.github.io/quietinbox-privacy.html` is 404, as the docs say. en/zh-Hant `RELEASE.md` match on channel, CI jobs, keystore-outside-repo, and the `gplay` steps. No release job is claimed; `.gitlab-ci.yml` has none. `.github/ISSUE_TEMPLATE/compatibility_report.yml` and `.github/workflows/ci.yml` exist and are read by `tools/tests/test_compatibility_docs.py`.
- Issue statement in `CLAUDE.md:150` matches `tools/migration/gh_issues_backup.json`: ImL1s #1–#17 are present (aa/GitLab #2–#18; #18’s body is “Migrated from ImL1s/quietinbox#17” and is OPEN); ImL1s #22–#27 are the six `audit-2` area issues; open rows are #18 and #26–#32.
- `6d5dc28` strings: `action_export` / `action_restore` in all five catalogues (`Export`/`Restore`, `匯出`/`還原`, `导出`/`恢复`, `エクスポート`/`復元`, `내보내기`/`복원`), aligned with each locale’s `backup_export` / `backup_import`. `python3 tools/check-strings.py`: 0 errors, 0 warnings.
- Cherry-picks `bc6c3f1`, `f0ea096`, `9a4a370`, `7128e48`: no tokens, no email addresses, and no `/Users` or `/home` paths in the added files. `7128e48` is a pure rename of the script and `gh_issues_backup.json` into `tools/migration/`; `BACKUP_PATH` is `dirname(__file__)` plus that JSON, and nothing else references the old path. `AGENTS.md` is the oh-my-grok fragment with no secrets; `.gitignore` ignores `.omg/`, `.agents/`, and `.grok/`. Appropriate to keep.
