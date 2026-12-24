# Building QuietInbox

> 繁體中文：[docs/zh-Hant/BUILDING.md](zh-Hant/BUILDING.md)

From an empty computer to the app on a phone. You need no account, no key and no file that is not in this
repository. What only the maintainer can do is [at the end](#what-you-cannot-do-and-the-way-without-it).

## 1. Tools

| Tool | Version | Why this one |
| --- | --- | --- |
| Git | any | |
| JDK | **17** | The build asks for 17 by number and does not download it. A newer JDK alone is not enough. |
| Android SDK | command-line tools | The build fetches the platform (37.0) and the build tools (36.0.0) itself once you have accepted the licences. |
| Python | 3.9 or later | Only for the checks in `tools/`. No packages. |

Android Studio is not needed. If you have it, you have the SDK and its licences, but Studio brings a newer JDK:
install JDK 17 too, then go on with step 3.

Without Android Studio, on macOS or Linux:

1. JDK 17, for example from <https://adoptium.net/temurin/releases/?version=17>. Then set `JAVA_HOME` to it.
   On macOS that is the folder `Contents/Home` inside the unpacked JDK.
2. "Command line tools only" from <https://developer.android.com/studio#command-line-tools-only>. Unpack the
   file so that `sdkmanager` ends up in `$ANDROID_HOME/cmdline-tools/latest/bin/`:

```bash
export ANDROID_HOME=$HOME/Library/Android/sdk        # Linux: $HOME/Android/Sdk
mkdir -p "$ANDROID_HOME/cmdline-tools"
unzip commandlinetools-*.zip -d "$ANDROID_HOME/cmdline-tools"
mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
```

## 2. Licences and `adb`

```bash
export ANDROID_HOME=$HOME/Library/Android/sdk        # Linux: $HOME/Android/Sdk
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
sdkmanager --licenses                                 # older tools ask here: read, answer y
sdkmanager "platform-tools"                           # adb, to install the app
```

Version 24 of the command-line tools (December 2026) says that `sdkmanager` is deprecated and that `--licenses` is
no longer needed. Both lines still work. These tools record your agreement to the
[SDK terms](https://developer.android.com/studio/terms) when they install the first package, and the build needs that
record: do not skip the second line.

## 3. Get the code, build, test

```bash
git clone https://gitlab.com/aa22396584/quietinbox.git
cd quietinbox
./gradlew :app:assembleDebug                          # the app
./gradlew test                                        # every test that needs no phone
```

The app is `app/build/outputs/apk/debug/app-debug.apk`. Its name on the phone is `dev.quietinbox.app.debug`,
so it can stand beside the released app and cannot touch its data.

The first build downloads Gradle, the libraries and the SDK packages. Measured on 2026-12-24 on an Apple silicon
Mac with 12 cores and 24 GB of memory, from an empty home folder: tools 80 seconds, first build 4 minutes, tests
45 seconds. A slower line or computer needs longer. It all took about 4 GB of disk, without an emulator; Gradle may take
4 GB of memory for itself (`gradle.properties`). Linux is what the project's pipeline uses; Windows was not tried.

## 4. Put it on a phone or an emulator

A phone: switch on USB debugging, connect it, then

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

An emulator (5.5 GB of disk; on an Intel or AMD computer write `x86_64` for `arm64-v8a`):

```bash
sdkmanager "emulator" "system-images;android-36;google_apis;arm64-v8a"
avdmanager create avd -n quietinbox -k "system-images;android-36;google_apis;arm64-v8a" -d pixel_8
"$ANDROID_HOME/emulator/emulator" -avd quietinbox &
adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 1; done'
adb install app/build/outputs/apk/debug/app-debug.apk
```

On a real phone the debug build saves real notifications of the apps you switch on, and it does not block
screenshots. For a look around, use an emulator.

Try it without a real message:

```bash
# made-up conversations, only in debug builds
adb shell am broadcast -a dev.quietinbox.debug.DEMO --es op seed \
    -n dev.quietinbox.app.debug/dev.quietinbox.debug.DemoReceiver

# a real notification from the shell: give access, add "com.android.shell" under Capture > Add app, then post
adb shell cmd notification allow_listener \
    dev.quietinbox.app.debug/dev.quietinbox.platform.capture.QuietInboxListenerService
adb shell cmd notification post -S messaging -t "Alice" tag "hello"
```

## 5. See for yourself that it cannot use the network

```bash
tools/check-permissions.sh app/build/outputs/apk/debug/app-debug.apk
```

It prints every permission of the finished app and fails when one of them is for the network.

## 6. Before you send a change

```bash
./gradlew test :app:lintDebug
python3 tools/check-strings.py
python3 -m unittest discover -s tools/tests -p 'test_*.py'
```

Tests that need Android (the encrypted database, keys, backup, screen readers) run on an emulator. Name the
device, because the task otherwise runs on every device that is connected, and take one module at a time:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew --no-parallel :platform:storage:connectedDebugAndroidTest
```

The others are `:platform:crypto`, `:platform:backup`, `:platform:media`, `:core:designsystem`, `:app`, and
`:feature:` with `analytics`, `conversation`, `health`, `inbox`, `onboarding`, `settings`. What each one
proves: [TEST_MATRIX.md](TEST_MATRIX.md). The pipelines of this project run on its own machines, so a fork
gets none: run the commands above.

## What you cannot do, and the way without it

| | Why | Instead |
| --- | --- | --- |
| Sign as this project | The key is not in the repository. | `./gradlew :app:assembleRelease` needs no key and writes `app-release-unsigned.apk`. To install it, sign it with a key of your own (below). |
| Update an installed release with your build | Android accepts an update only with the same signature. | Use the debug build beside it, or make a backup, remove the app, install yours, restore. |
| Publish under `dev.quietinbox.app` | The name is taken on Google Play. | Change `applicationId` in `app/build.gradle.kts`. |

A key of your own: make it once with `keytool` (part of the JDK) and put it **outside** the repository.

```bash
keytool -genkeypair -keystore ~/my-quietinbox.jks -alias mine -keyalg RSA -keysize 4096 -validity 10000
```

Then write `keystore.properties` in the root of the repository; git ignores it:

```properties
storeFile=/absolute/path/to/my-quietinbox.jks
storePassword=…
keyAlias=mine
keyPassword=…
```

`./gradlew :app:assembleRelease` now writes `app/build/outputs/apk/release/app-release.apk`, signed.

## When it fails

| It says | Do this |
| --- | --- |
| `Unable to locate a Java Runtime`, `JAVA_HOME is not set` | Step 1: JDK 17 and `JAVA_HOME`. |
| `Cannot find a Java installation … matching … languageVersion=17` | Another JDK was found. Install 17 beside it. |
| `SDK location not found` | `export ANDROID_HOME=…` in the same terminal. |
| `some licences have not been accepted` | Step 2, both `sdkmanager` lines, with the same `ANDROID_HOME`. |
| `Dependency verification failed` | A download differs from the checksum in `gradle/verification-metadata.xml`. If you did not change a dependency, do not switch the check off: report it. After a change of dependencies see [RELEASE.md](RELEASE.md#dependency-verification). |
| Out of memory, or the Gradle daemon disappears | `./gradlew --no-parallel …`, one module at a time. |
| `aapt2 not found` from a script in `tools/` | `ANDROID_HOME` is not set, or nothing was built yet. |
