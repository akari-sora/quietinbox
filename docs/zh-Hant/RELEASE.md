# 發布流程

> English: [../RELEASE.md](../RELEASE.md)

靜讀在兩個管道發布**同一個二進位檔**（見 ADR-0006）：

| 管道 | 價格 | 簽章 | 方式 |
| --- | --- | --- | --- |
| GitLab Releases | 免費（GPL-3.0-or-later） | 專案 upload key | 手動：簽章 APK 放在 generic package registry，由 release 連結過去 |
| Google Play（`dev.quietinbox.app`） | 付費、一次性 | Google Play App Signing（upload key 同上） | 在維護者機器用 `gplay`；只打 tag 不會動到 Play |

Play 會重新簽章商店版本，所以兩種安裝無法互相更新；使用者擇一即可。

開發主倉、issue 與 merge request：`https://gitlab.com/aa22396584/quietinbox`（`origin`）。
鏡像：`https://codeberg.org/ImL1s/quietinbox`（落後：2026-12-24 時沒有 `v0.1.4` 之後的 tag）。`https://github.com/ImL1s/quietinbox`、
`https://github.com/aa22396584/quietinbox` 與 `https://github.com/aa22396584` 都回 HTTP 404，
所以 `.github/workflows/ci.yml` 與 `release.yml` 不會再跑。`.github/` 留在 repo 裡：
`tools/tests/test_compatibility_docs.py` 會讀 `.github/ISSUE_TEMPLATE/compatibility_report.yml`
與 `.github/workflows/ci.yml`。

CI 是 `.gitlab-ci.yml`，跑在專案自己的 runner（這個專案已停用 GitLab shared runners，
所以 fork 不會有 pipeline）。job：`host-gate`（`python3 tools/check-strings.py`，接著
`python3 -m unittest discover -s tools/tests -p 'test_*.py' -v`）、`jvm-tests`（`./gradlew test`）、
`assemble`（另外跑 `tools/check-strings.py`；然後 `:app:assembleDebug`、`:app:assembleRelease`、
`:app:lintDebug`，以及對 `app-release-unsigned.apk` 跑 `tools/check-permissions.sh`）、
`instrumented-api29` 與 `instrumented-api35`（runner 標籤 `kvm`；
`tools/ci-run-emulator.sh --require-kvm`，然後 `tools/check-instrumented.sh`）。沒有 release job。

## 一次性設定（本 repo 已完成）

- Upload keystore 產生在 repo 之外（RSA-4096；位置與 alias 寫在維護者的 `keystore.properties`；憑證
  SHA-256 `A8:2B:DD:BE:0B:E7:87:5E:06:7C:02:90:14:8B:58:46:DA:E6:DE:FB:B0:67:A5:B4:C8:CF:B0:B9:80:BE:DF:29`）。
  `keystore.properties`（已 gitignore）讓 Gradle 的 `release` signing config 指向它。
- Upload keystore 由維護者保管，repo 裡沒有 keystore。`QUIETINBOX_KEYSTORE_*` 這些 GitHub Actions
  secrets 已無法使用。
- Play Console 已建立付費 App；商店文案與圖片放在 `fastlane/metadata/android/`
  （15 種語言，見 `docs/zh-Hant/LANGUAGES.md`）。商店文案與圖片用 `gplay` 從這些檔案同步（步驟 5），
  新的商店語言也是這樣建立。
- 隱私權政策：<https://pages.stickerstudio.xyz/quietinbox-privacy.html>。Play 商店頁連的就是這個網址
  （2026-10-13 確認）。它由 `aa22396584/ImL1s.github.io` repo 用 Vercel CLI 部署。不要直接改那邊的網頁：
  內容就是 App「設定 > 關於」顯示的那一份（`feature/settings/src/main/res/raw*/privacy.md`）。
  `python3 tools/release-texts.py` 會由它產生 `docs/quietinbox-privacy.html`，用來取代那個 repo 裡的
  `quietinbox-privacy.html`。舊網址 `https://iml1s.github.io/quietinbox-privacy.html` 回 404；
  Codeberg 副本 `https://iml1s.codeberg.page/quietinbox-privacy.html` 已過時（原始碼連結指向 GitHub）。

## 發布一個版本

1. 在 `app/build.gradle.kts` 提高 `versionCode` / `versionName`；在 `CHANGELOG.md` 新增版本段落，並新增
   `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`（≤ 500 字元）。新增或更換的函式庫要寫進 `NOTICE`。接著跑
   `python3 tools/release-texts.py`，產生 `fastlane/release-notes.json`、隱私權政策的各份副本，以及 App「關於」裡顯示的
   `NOTICE` 副本；沒跑的話 `tools/check-strings.py` 會失敗。
   App 如果多讀取、多保存或多輸出了什麼，要先改政策內容與日期。
2. 本機跑閘門：`./gradlew test :app:assembleRelease && tools/check-permissions.sh app/build/outputs/apk/release/app-release.apk`，
   把 release APK 裝到裝置上，走過 changelog 裡每一條使用者可見的流程。
   每次安裝都必須包含全部 15 種語言，因為 Android 13 以前，App 內的語言選擇沒辦法再下載語言
   （`bundle { language { enableSplit = false } }`，`tools/check-strings.py` 會檢查）。要看手機實際拿到什麼：
   用 `bundletool build-apks --bundle … --device-spec …` 模擬只設定一種語言的裝置，再對每個 APK 跑
   `aapt2 dump configurations`。
3. 獨立審查（名單見 `docs/reviews/README.md`）；修正；再審。
   政策網頁要在它所描述的版本交給任何人**之前**先發布，並實際打開看一次。再以未登入的狀態，把商店文案和
   「設定 > 關於」裡的每個網址都打開一次：商店頁曾經連到一個回 404 的 repository。
4. GitLab release 由維護者手動建立。沒有 release job，所以 `v*` tag 不會發布 release，也不會碰 Play。
   用 upload key 在本機建簽章 APK，上傳到 generic package registry，再建 release 並掛上該資產連結。
   發布文要寫出檔案的 SHA-256，並附上 `NOTICE` 的連結。
   `v0.1.4` 於 2026-09-26 建立；簽章 APK 連結是
   `https://gitlab.com/api/v4/projects/aa22396584%2Fquietinbox/packages/generic/quietinbox/0.1.4/quietinbox-0.1.4-release.apk`，
   另外連到 Google Play。最新版：
   `https://gitlab.com/aa22396584/quietinbox/-/releases/permalink/latest`。
5. Google Play（刻意觸發，在維護者機器）。0.1.4 於 2026-09-08 經舊的 GitHub `workflow_dispatch` 上到
   production（歷史）。之後比照 0.1.2，走一個 `gplay` edit：
   `edits create` → `bundles upload --file dist/quietinbox-<version>.aab` → `sync import-listings --dir fastlane/metadata/android`
   → `images plan --dir fastlane/metadata/android`（要換掉某語系的截圖時先 `images delete-all --type phoneScreenshots --confirm`：Play 最多留 8 張）→ `images sync --dir fastlane/metadata/android`
   → `tracks update --track production --releases @releases.json`（`status: completed`、`versionCodes`、`releaseNotes` = `fastlane/release-notes.json`）
   → `deobfuscation upload --apk-version <versionCode> --file dist/quietinbox-<version>-mapping.txt`
   （旗標是 `--apk-version`，不是 `--version-code`；少了這一步，Play Vitals 的堆疊就會像 0.1.2 一樣是混淆的，
   而且事後無法重建 mapping——要用與已上傳 bundle 同一份本機建置的 mapping，之後重建的對不上）
   → `edits validate` → `edits commit`。平板截圖有換時，`--type tenInchScreenshots` 也要一起刪。
   這裡上傳的 AAB 就是那次維護者機器上的建置。之後再重建會用同一把金鑰簽章，但位元組可能不同
   （尚無可重現建置比對）。

### 0.2.0（versionCode 10）的檔案

2026-12-24 由 `113c3d9f94de58dbb8a708165619de15c3ff33a1` 建置（兩個檔案裡都有記錄；之後的 commit 只改文件和一個測試，
所以歷史要保留這個 commit，不要 squash）。在另一台機器上以沒有金鑰的方式建置，再在維護者的 Mac 上用上述 upload key 簽章
（APK 用 `apksigner`，bundle 用 `jarsigner`）；`tools/check-permissions.sh` 檢查的是簽章後的 APK。
Bundle 裡也有自己的對照表（`BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map`）。

| 檔案 | SHA-256 |
| --- | --- |
| `quietinbox-0.2.0-10.aab` | `0ff60d172b7623516e8183d50871976312c0c3882e5d2bc380445f7e496f8838` |
| `quietinbox-0.2.0-release.apk` | `30d28211f3d86a0f5701082d4ed6f9ed5d118c829ea28bf38fb472fd959ee4b0` |

用 `bundletool` 1.18.1 對這個 bundle 模擬只設定英文的手機（Android 8、11、12L）：拿到的是一個含全部 15 種語言的
base APK，沒有按語言拆分。

## 截圖

`tools/demo-screenshots.sh <serial> <locale> <out-dir>` 會把完全虛構的示範資料載入 debug 版並逐頁截圖；
15 種語言的商店截圖都放在 `fastlane/metadata/android/<locale>/images/`；`docs/screenshots/` 只留 README 會連到的五種
（en-US、zh-TW、zh-CN、ja-JP、ko-KR）。

## 相依套件驗證

`gradle/verification-metadata.xml` 為每個解析到的 artifact 固定 sha256，CI 遇到未列出的就會失敗。
變更相依套件後，請用**冷**快取重新產生，這樣 Linux CI 會解析到的 parent / BOM pom 與 module 才會被記錄（熱快取會略過它們）：

```sh
GRADLE_USER_HOME=/tmp/gradle-cold JAVA_HOME=<jdk17> ./gradlew --no-daemon \
  --write-verification-metadata sha256 --dry-run \
  test :app:assembleDebug :app:assembleRelease :app:bundleRelease :app:lintDebug \
  :platform:storage:assembleDebugAndroidTest :platform:crypto:assembleDebugAndroidTest
```

把 `gradle/verification-metadata.dryrun.xml` 與已提交的檔案比對後採用。`aapt2` 以名稱信任，因為每種主機 OS 解析到的 jar 不同。
