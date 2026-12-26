# Release process

> 繁體中文：[docs/zh-Hant/RELEASE.md](zh-Hant/RELEASE.md)

QuietInbox ships the **same binary** in two places (see ADR-0006):

| Channel | Price | Signing | How |
| --- | --- | --- | --- |
| GitLab Releases | free (GPL-3.0-or-later) | project upload key | by hand: signed APK on the generic package registry, linked from the release |
| Google Play (`dev.quietinbox.app`) | paid, one-time | Google Play App Signing (same upload key) | `gplay` from a maintainer machine; a tag never touches Play |

The two installs cannot update over each other because Play re-signs the store copy; users pick one.

Development home, issues and merge requests: `https://gitlab.com/aa22396584/quietinbox` (`origin`).
Mirror: `https://codeberg.org/ImL1s/quietinbox` (behind: on 2026-12-24 it had no tag after `v0.1.4`). `https://github.com/ImL1s/quietinbox`,
`https://github.com/aa22396584/quietinbox` and `https://github.com/aa22396584` return HTTP 404, so
`.github/workflows/ci.yml` and `release.yml` cannot run. Leave `.github/` in the tree:
`tools/tests/test_compatibility_docs.py` reads `.github/ISSUE_TEMPLATE/compatibility_report.yml`
and `.github/workflows/ci.yml`.

CI is `.gitlab-ci.yml`, on the project's own runners (GitLab shared runners are disabled, so a fork gets
no pipeline). Jobs: `host-gate` (`python3 tools/check-strings.py`, then
`python3 -m unittest discover -s tools/tests -p 'test_*.py' -v`), `jvm-tests` (`./gradlew test`),
`assemble` (also `tools/check-strings.py`; then `:app:assembleDebug`, `:app:assembleRelease`,
`:app:lintDebug`, and `tools/check-permissions.sh` on `app-release-unsigned.apk`),
`instrumented-api29` and `instrumented-api35` (runner tag `kvm`;
`tools/ci-run-emulator.sh --require-kvm`, then `tools/check-instrumented.sh`). No release job.

## One-time setup (done for this repository)

- Upload keystore generated outside the repo (RSA-4096, certificate SHA-256
  `A8:2B:DD:BE:0B:E7:87:5E:06:7C:02:90:14:8B:58:46:DA:E6:DE:FB:B0:67:A5:B4:C8:CF:B0:B9:80:BE:DF:29`).
  The maintainer's `keystore.properties` (gitignored) holds its place and alias and points the Gradle `release`
  signing config at it.
- The upload keystore lives with the maintainer; no keystore is in the repo. The `QUIETINBOX_KEYSTORE_*`
  GitHub Actions secrets are unusable.
- Play Console app created (paid), listing texts and graphics live in `fastlane/metadata/android/`
  (15 languages, see `docs/LANGUAGES.md`). Listing texts and images are synced from those files with
  `gplay` (step 5), which also creates a new listing language.
- Privacy policy: <https://pages.stickerstudio.xyz/quietinbox-privacy.html>. The Play listing links
  this URL (checked 2026-10-13). It is published from the `aa22396584/ImL1s.github.io` repo by a
  Vercel CLI deploy. Do not edit the page there: its text is the one the app shows under Settings >
  About (`feature/settings/src/main/res/raw*/privacy.md`). `python3 tools/release-texts.py` writes
  `docs/quietinbox-privacy.html` from it, which replaces `quietinbox-privacy.html` in that repo. The old URL
  `https://iml1s.github.io/quietinbox-privacy.html` returns 404, and the Codeberg copy
  `https://iml1s.codeberg.page/quietinbox-privacy.html` is stale (its source links go to GitHub).

## Cutting a release

1. Bump `versionCode` / `versionName` in `app/build.gradle.kts`; add the version section to
   `CHANGELOG.md` and a `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`
   (≤ 500 chars). A new or changed library goes into `NOTICE`. Then `python3 tools/release-texts.py` writes `fastlane/release-notes.json`, the
   copies of the privacy policy and the copy of `NOTICE` that the app shows under About; `tools/check-strings.py` fails until it has run. When the app reads,
   keeps or lets out anything new, the policy and its date change first.
2. Run the gate locally: `./gradlew test :app:assembleRelease && tools/check-permissions.sh app/build/outputs/apk/release/app-release.apk`,
   install the release APK on a device and walk every user-facing flow in the changelog.
   Every install must contain all 15 languages, because the choice inside the app cannot download one
   before Android 13 (`bundle { language { enableSplit = false } }`, required by `tools/check-strings.py`).
   To see what a phone gets: `bundletool build-apks --bundle … --device-spec …` for a device with one
   language, then `aapt2 dump configurations` on each APK of the set.
3. Independent review (`docs/reviews/README.md` roster); fix; re-review.
   Publish the policy page **before** the version it describes goes to anybody, and open it once.
   Then open every address in the listing texts and under Settings > About, signed out: the listing
   once pointed at a repository that answers 404.
4. The maintainer makes the GitLab release by hand. There is no release job, so a `v*` tag does not
   publish a release and does not touch Play. Build the signed APK locally with the upload key,
   upload it to the generic package registry, and create the release with that asset link. The release text
   names the SHA-256 of the file, and `NOTICE` is linked next to it. `v0.1.4`
   was created on 2026-09-26; the signed APK link is
   `https://gitlab.com/api/v4/projects/aa22396584%2Fquietinbox/packages/generic/quietinbox/0.1.4/quietinbox-0.1.4-release.apk`,
   plus a Google Play link. Latest:
   `https://gitlab.com/aa22396584/quietinbox/-/releases/permalink/latest`.
5. Google Play (deliberate, maintainer machine). 0.1.4 went to production on 2026-09-08 via the old
   GitHub `workflow_dispatch` (historical). From now on, one `gplay` edit, as done for 0.1.2:
   `edits create` → `bundles upload --file dist/quietinbox-<version>.aab` → `sync import-listings --dir fastlane/metadata/android`
   → `images plan --dir fastlane/metadata/android` (and `images delete-all --type phoneScreenshots --confirm` for a locale whose
   screenshots are being replaced: Play keeps at most 8) → `images sync --dir fastlane/metadata/android` →
   `tracks update --track production --releases @releases.json` (`status: completed`, `versionCodes`, `releaseNotes` = `fastlane/release-notes.json`)
   → `deobfuscation upload --apk-version <versionCode> --file dist/quietinbox-<version>-mapping.txt`
   (the flag is `--apk-version`, not `--version-code`; without this step Play Vitals stacks stay obfuscated,
   as 0.1.2's are, and the mapping for a build cannot be reconstructed later — use the mapping from the same
   local build as the uploaded bundle; a later rebuild does not match) → `edits validate` → `edits commit`.
   Delete `--type tenInchScreenshots` as well when the tablet set changed.
   The AAB uploaded here is the one from that maintainer-machine build. A later rebuild is signed with
   the same key but may differ in bytes (no reproducible-build comparison yet).

### The files of 0.2.1 (versionCode 11)

Built on 2026-12-26 from `988c8851555dbac6f063482c2c0d7bef9663ab7a`, in the same way as those of 0.2.0 below.

| File | SHA-256 |
| --- | --- |
| `quietinbox-0.2.1-11.aab` | `dcf98e7ad5af41b4c5a1e0d61c9fc222b19559858832fec2364d500da11c0c7b` |
| `quietinbox-0.2.1-release.apk` | `349717d799112fdea520b5442f70480ef9231cedcbe05cd01ee8a36c53da5613` |

### The files of 0.2.0 (versionCode 10)

Built on 2026-12-24 from `e733b12e2d4930792d00d215557324e607526190` (recorded in both files; the commit after it changes documents only,
so keep it in the history: no squash). Built without a key on another machine and signed with the upload key above
on the maintainer's Mac (`apksigner` for the APK, `jarsigner` for the bundle); `tools/check-permissions.sh` ran on the signed APK.
The bundle also holds its own mapping (`BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map`).

| File | SHA-256 |
| --- | --- |
| `quietinbox-0.2.0-10.aab` | `9b41d885fdac96ee62ce3f4333125ee94d0b5032ad749949270c57b46f3a9167` |
| `quietinbox-0.2.0-release.apk` | `203b3120ed0f7c91fb026679de1a12f0e685ea2f82c84da12847b8db27fe524f` |

`bundletool` 1.18.1 on this bundle, for a phone set to English only on Android 8, 11 and 12L: one base APK
with all 15 languages, no language split.

## Screenshots

`tools/demo-screenshots.sh <serial> <locale> <out-dir>` seeds the debug build with fully synthetic
demo data and captures every screen. The store pictures of all 15 languages live under
`fastlane/metadata/android/<locale>/images/`; `docs/screenshots/` keeps copies of the five that the
README links to (en-US, zh-TW, zh-CN, ja-JP, ko-KR).

## Dependency verification

`gradle/verification-metadata.xml` pins a sha256 for every resolved artifact and CI fails on anything
unlisted. After changing dependencies, regenerate it from a **cold** cache so the parent/BOM poms and
modules that Linux CI resolves are recorded too (a warm cache skips them):

```sh
GRADLE_USER_HOME=/tmp/gradle-cold JAVA_HOME=<jdk17> ./gradlew --no-daemon \
  --write-verification-metadata sha256 --dry-run \
  test :app:assembleDebug :app:assembleRelease :app:bundleRelease :app:lintDebug \
  :platform:storage:assembleDebugAndroidTest :platform:crypto:assembleDebugAndroidTest
```

Diff `gradle/verification-metadata.dryrun.xml` against the checked-in file, then adopt it. `aapt2` is
trusted by name because each host OS resolves a different jar.
