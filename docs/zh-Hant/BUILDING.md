# 建置靜讀

> English: [docs/BUILDING.md](../BUILDING.md)

從一台空的電腦，到手機上的 App。你不需要帳號、不需要金鑰，也不需要任何不在這個儲存庫裡的檔案。
只有維護者做得到的事寫在[最後](#你做不到的事以及替代做法)。

## 1. 工具

| 工具 | 版本 | 原因 |
| --- | --- | --- |
| Git | 不限 | |
| JDK | **17** | 建置指定要 17，而且不會自動下載。只有更新的 JDK 是不夠的。 |
| Android SDK | command-line tools | 接受授權條款後，建置會自己下載 platform（37.0）和 build tools（36.0.0）。 |
| Python | 3.9 以上 | 只有 `tools/` 裡的檢查會用到，不需要安裝套件。 |

不需要 Android Studio。如果你已經有它，SDK 和授權也就有了，但它附的是較新的 JDK：請另外安裝 JDK 17，再看第 3 步。

沒有 Android Studio 時，在 macOS 或 Linux 上：

1. 安裝 JDK 17，例如從 <https://adoptium.net/temurin/releases/?version=17> 下載，再把 `JAVA_HOME` 設成它的位置。
   在 macOS 上是解壓縮後 JDK 裡的 `Contents/Home` 資料夾。
2. 從 <https://developer.android.com/studio#command-line-tools-only> 下載「Command line tools only」。解壓縮後，
   `sdkmanager` 必須在 `$ANDROID_HOME/cmdline-tools/latest/bin/` 裡：

```bash
export ANDROID_HOME=$HOME/Library/Android/sdk        # Linux：$HOME/Android/Sdk
mkdir -p "$ANDROID_HOME/cmdline-tools"
unzip commandlinetools-*.zip -d "$ANDROID_HOME/cmdline-tools"
mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
```

## 2. 授權條款與 `adb`

```bash
export ANDROID_HOME=$HOME/Library/Android/sdk        # Linux：$HOME/Android/Sdk
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
sdkmanager --licenses                                 # 舊版工具會在這裡問：讀過後回答 y
sdkmanager "platform-tools"                           # adb，用來安裝 App
```

第 24 版 command-line tools（2026 年 12 月）會說 `sdkmanager` 已被取代，也不再需要 `--licenses`。這兩行仍然可用：新版工具在安裝
第一個套件時，才記錄你同意 [SDK 條款](https://developer.android.com/studio/terms)，所以請不要跳過第二行。建置需要這份紀錄。

## 3. 取得程式碼、建置、測試

```bash
git clone https://gitlab.com/aa22396584/quietinbox.git
cd quietinbox
./gradlew :app:assembleDebug                          # App
./gradlew test                                        # 所有不需要手機的測試
```

App 在 `app/build/outputs/apk/debug/app-debug.apk`。它在手機上的套件名稱是 `dev.quietinbox.app.debug`，
所以可以和正式版並存，也碰不到正式版的資料。

第一次建置會下載 Gradle、函式庫和 SDK 套件。2026-12-24 在一台 12 核心、24 GB 記憶體的 Apple 晶片 Mac 上，從空的
家目錄開始實測：工具 80 秒、第一次建置 4 分鐘、測試 45 秒。網路或電腦較慢時會更久。全部約占 4 GB 磁碟，
不含模擬器；Gradle 本身最多會用 4 GB 記憶體（`gradle.properties`）。專案的 pipeline 用的是 Linux；Windows 沒有試過。

## 4. 裝到手機或模擬器

手機：開啟 USB 偵錯並接上電腦，然後

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

模擬器（需要 5.5 GB 磁碟；Intel 或 AMD 的電腦請把 `arm64-v8a` 改成 `x86_64`）：

```bash
sdkmanager "emulator" "system-images;android-36;google_apis;arm64-v8a"
avdmanager create avd -n quietinbox -k "system-images;android-36;google_apis;arm64-v8a" -d pixel_8
"$ANDROID_HOME/emulator/emulator" -avd quietinbox &
adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 1; done'
adb install app/build/outputs/apk/debug/app-debug.apk
```

在真的手機上，debug 版會保存你開啟的 App 的真實通知，而且不會擋截圖。只是想看看的話，請用模擬器。

不用真實訊息也能試：

```bash
# 虛構的對話，只有 debug 版才有
adb shell am broadcast -a dev.quietinbox.debug.DEMO --es op seed \
    -n dev.quietinbox.app.debug/dev.quietinbox.debug.DemoReceiver

# 從 shell 發一則真的通知：給存取權，在「記錄 → 新增 App」加入 com.android.shell，再發送
adb shell cmd notification allow_listener \
    dev.quietinbox.app.debug/dev.quietinbox.platform.capture.QuietInboxListenerService
adb shell cmd notification post -S messaging -t "Alice" tag "hello"
```

## 5. 自己確認它不能用網路

```bash
tools/check-permissions.sh app/build/outputs/apk/debug/app-debug.apk
```

它會列出完成的 App 的每一項權限；只要有一項和網路有關就會失敗。

## 6. 送出修改之前

```bash
./gradlew test :app:lintDebug
python3 tools/check-strings.py
python3 -m unittest discover -s tools/tests -p 'test_*.py'
```

需要 Android 的測試（加密資料庫、金鑰、備份、螢幕閱讀器）在模擬器上跑。請指定裝置，否則會在每一台接上的裝置上執行；
一次跑一個模組：

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew --no-parallel :platform:storage:connectedDebugAndroidTest
```

其他模組是 `:platform:crypto`、`:platform:backup`、`:platform:media`、`:core:designsystem`、`:app`，以及 `:feature:`
底下的 `analytics`、`conversation`、`health`、`inbox`、`onboarding`、`settings`。各自證明什麼，見
[TEST_MATRIX.md](TEST_MATRIX.md)。這個專案的 pipeline 跑在自己的機器上，所以 fork 不會有 pipeline：請自己執行上面的指令。

## 你做不到的事，以及替代做法

| | 原因 | 替代做法 |
| --- | --- | --- |
| 用這個專案的名義簽章 | 金鑰不在儲存庫裡。 | `./gradlew :app:assembleRelease` 不需要金鑰，會產生 `app-release-unsigned.apk`。要安裝它，請用你自己的金鑰簽章（見下方）。 |
| 用你的建置更新已安裝的正式版 | Android 只接受相同簽章的更新。 | 並存使用 debug 版；或先備份、移除 App、安裝你的版本，再還原。 |
| 以 `dev.quietinbox.app` 上架 | 這個名稱在 Google Play 已被使用。 | 修改 `app/build.gradle.kts` 裡的 `applicationId`。 |

你自己的金鑰：用 `keytool`（JDK 內建）產生一次，並放在儲存庫**外面**。

```bash
keytool -genkeypair -keystore ~/my-quietinbox.jks -alias mine -keyalg RSA -keysize 4096 -validity 10000
```

再在儲存庫根目錄寫一個 `keystore.properties`；git 會忽略它：

```properties
storeFile=/absolute/path/to/my-quietinbox.jks
storePassword=…
keyAlias=mine
keyPassword=…
```

現在 `./gradlew :app:assembleRelease` 會產生已簽章的 `app/build/outputs/apk/release/app-release.apk`。

## 失敗的時候

| 訊息 | 做法 |
| --- | --- |
| `Unable to locate a Java Runtime`、`JAVA_HOME is not set` | 第 1 步：JDK 17 和 `JAVA_HOME`。 |
| `Cannot find a Java installation … matching … languageVersion=17` | 找到的是別的 JDK。請另外安裝 17。 |
| `SDK location not found` | 在同一個終端機執行 `export ANDROID_HOME=…`。 |
| `some licences have not been accepted` | 第 2 步的兩行 `sdkmanager` 都要執行，而且 `ANDROID_HOME` 要相同。 |
| `Dependency verification failed` | 下載的檔案和 `gradle/verification-metadata.xml` 的校驗碼不同。如果你沒有改相依套件，請不要關掉檢查，而是回報。改過相依套件後的做法見 [RELEASE.md](RELEASE.md)。 |
| 記憶體不足，或 Gradle daemon 消失 | `./gradlew --no-parallel …`，一次一個模組。 |
| `tools/` 的腳本說 `aapt2 not found` | 沒有設定 `ANDROID_HOME`，或還沒有建置過。 |
