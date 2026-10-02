# Round 51 brief — integration candidate catch-up, `76fb527..66c9cf5`

Repository `<repo>`, branch `integration/gitlab-candidate-20260922` (Draft !7), HEAD `66c9cf5`.
Baseline is the last reviewed candidate head `76fb527`. Review `git diff 76fb527..66c9cf5` and the
individual commits below. Read-only: do not run Gradle in the working tree (a device run is in
progress there); `git show`, `git diff`, `git grep` and reading files are fine.

## What changed

1. `3590098` — merge of `main` (`f7412cc`) into the candidate. Conflicts: README, SECURITY (en,
   zh-Hant) and the five store `full_description.txt` took main's GitLab-release wording;
   `docs/TEST_MATRIX.md` and `docs/zh-Hant/TEST_MATRIX.md` keep the candidate's test counts with
   main's string-catalogue row; CHANGELOG keeps both Tests/CI entries.
2. `bc6c3f1`, `f0ea096`, `9a4a370` — cherry-picks of three commits that only lived on
   `feat/issue32-empty-conversation-safety-20260913` (round 46–49 review prompts, the one-off
   GitHub→GitLab issue migration script and its backup JSON, `.gitignore` entries and
   `AGENTS.md`). `7128e48` moves the migration pair under `tools/migration/`. The fourth commit on
   that branch, `2a5b38a`, was not carried: main and the candidate each superseded it.
3. `7b284fc` — `tools/ci-run-emulator.py`: Darwin returns EPERM from `killpg` while the owned
   group's leader is exiting or an unreaped zombie; `signal_group` reaps it and retries.
4. `34f2619` — Health source row: adapter line and tier label moved under the row at full width
   (the four trailing controls left ~110dp); remove icon; `SourceBadge(label = …)` so a missing app
   does not get a monogram from its package's last segment. New instrumented test
   `SourceVerificationTagSemanticsTest.aSourceRowOnANarrowPhoneShowsTheWholeTierLabel`.
5. `6d5dc28` — Settings: `backupOperation` (EXPORT/IMPORT) replaces the boolean; the running row
   shows progress + Stop, the other row's action is disabled; `backupInProgress` stays as a derived
   property (used by `SettingsBackupAbortTest`). Short row actions `action_export` /
   `action_restore` in all five catalogues.
6. `7966a1c` — navigation labels one line with ellipsis; `StatTile` label hyphenates.
7. `66c9cf5` — `CLAUDE.md`, `docs/RELEASE.md`, `docs/zh-Hant/RELEASE.md`: GitLab release flow,
   GitHub 404, privacy policy on Codeberg, old issue numbers belong to `ImL1s/quietinbox`.

## Project rules to check against (from CLAUDE.md)

- No `INTERNET`; never act on source notifications; gaps shown, never hidden; honest labels.
- Docs must not run ahead of the code.
- Every user-facing string in all five catalogues with the same names/placeholders.
- Lint is a hard gate; no suppressions.
- "X must not happen" tests need a negative control that fails when the guard is removed.
- `CancellationException` is never swallowed; abort must not cancel "Delete everything".
- Instrumented `@Test` methods return `Unit`.

## Output

Verdict: APPROVE / APPROVE WITH MINOR FIXES / REQUEST CHANGES. Findings as Critical / Important /
Minor with `file:line` and the reason. Say what you checked and found fine, briefly.
