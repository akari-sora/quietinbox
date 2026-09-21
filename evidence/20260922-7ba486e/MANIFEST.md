# QuietInbox Verification Manifest — Integration Candidate 7ba486e

- **Source SHA**: `7ba486ec3bd3d2685e4f63afa196a885b64f10c8`
- **Generated At (UTC)**: `2026-09-22T02:12:00Z`
- **Target Platform**: `android_emulator` (`emulator-5554`, API 36, ABI `arm64-v8a`)

## Summary of Verifications

| Scope | Count / Metric | Status | Notes |
|---|---|---|---|
| Host Tests (7ba486e) | 43 / 43 | PASS | 37 check_instrumented + 6 compatibility_docs |
| Host Tests (Current) | 54 / 54 | PASS | +11 CI emulator lifecycle regression tests |
| JVM Unit Tests | 338 / 338 (36 suites) | PASS | 0 failed, 0 errors, 0 skipped |
| Android Instrumentation (API 36) | 156 unique tests (7 modules) | PASS | Full suite executed via am instrument; 1 timeout resolved on retest |
| Build & Lint | assembleDebug, assembleRelease, lintDebug | PASS | 0 lint errors |
| Permissions Gate | release unsigned APK | PASS | 0 network permissions (INTERNET absent) |

## Android Instrumentation Test Runs Breakdown

| Module | Runner Component | Executed | Passed | Log File |
|---|---|---|---|---|
| `:feature:health` | `dev.quietinbox.feature.health.test/androidx.test.runner.AndroidJUnitRunner` | 10 | 10 | `android_instrumentation/01_feature_health_instrumentation.log` |
| `:feature:onboarding` | `dev.quietinbox.feature.onboarding.test/androidx.test.runner.AndroidJUnitRunner` | 1 | 1 | `android_instrumentation/02_feature_onboarding_instrumentation.log` |
| `:platform:storage` | `dev.quietinbox.platform.storage.test/dev.quietinbox.platform.storage.HiltTestRunner` | 93 | 93 | `android_instrumentation/03_platform_storage_instrumentation.log` |
| `:platform:crypto` | `dev.quietinbox.platform.crypto.test/androidx.test.runner.AndroidJUnitRunner` | 2 | 2 | `android_instrumentation/04_platform_crypto_instrumentation.log` |
| `:platform:backup` (full) | `dev.quietinbox.platform.backup.test/androidx.test.runner.AndroidJUnitRunner` | 43 | 42 (1 timeout) | `android_instrumentation/05_platform_backup_full_instrumentation.log` |
| `:platform:backup` (retest) | `...BackupCancellationTest dev.quietinbox.platform.backup.test/...` | 3 | 3 | `android_instrumentation/06_platform_backup_retest_cancellation.log` |
| `:platform:media` | `dev.quietinbox.platform.media.test/androidx.test.runner.AndroidJUnitRunner` | 2 | 2 | `android_instrumentation/07_platform_media_instrumentation.log` |
| `:feature:conversation` | `dev.quietinbox.feature.conversation.test/androidx.test.runner.AndroidJUnitRunner` | 5 | 5 | `android_instrumentation/08_feature_conversation_instrumentation.log` |

## APK Digests

| Filename | Size (Bytes) | SHA-256 Checksum |
|---|---|---|
| `app-debug.apk` | 32847343 | `4e4646b64bae01fc7f6b28069f07f438efea7768f27ccd35bb6d7c99d10c2e7f` |
| `app-release-unsigned.apk` | 10822982 | `0abbbb995bed54e86658412b6a0471566defad0a6504348a744fb6bc97ec1575` |
| `backup-debug-androidTest.apk` | 35409901 | `427b74e5458af77737ff82498347e822cb9241091b0c1ae9a9ac8beef2523af0` |
| `conversation-debug-androidTest.apk` | 34756552 | `ddeb1f5f0150e6c5332f2bf14cdb5f24d000bc58f63ee034e9fbf3ca2f2c6e1e` |
| `crypto-debug-androidTest.apk` | 6847780 | `3f6811653b4fb9d7a9358cc5aca425ff8f9c91e05f05de069513a09eb6b30fd6` |
| `health-debug-androidTest.apk` | 34772940 | `82a64d741391a91663afba86f2d3bf02662574016582b266c724de57d4e9197b` |
| `media-debug-androidTest.apk` | 16674430 | `978a27778fcf03061457a1006937ec505cca9615eb1e4ff4e06598ebee94deb1` |
| `onboarding-debug-androidTest.apk` | 34723788 | `d3c09ff49317b78fd580df481c38976eaddd7324c556ad72561621869f034757` |
| `storage-debug-androidTest.apk` | 17175978 | `89a00a950649c8f82fc66f72ea45faa02df23b99eb28fd4d2b2e31c8353ce362` |

## Evidence Files (Raw Logs & Reports)

| Relative Path | Size (Bytes) | SHA-256 Checksum |
|---|---|---|
| `android_instrumentation/01_feature_health_instrumentation.log` | 7249 | `140c8303d3dc044fa356ec5df08e61aa2fcef0fc8f4314a1e438a3745cbeab4b` |
| `android_instrumentation/02_feature_onboarding_instrumentation.log` | 875 | `d8b91f09910249a2a57c6dead914519475089c843bd7e4a4d40ad62a4cf77f24` |
| `android_instrumentation/03_platform_storage_instrumentation.log` | 66953 | `68f25e70448ccc709db8a71544818b219bb4a2e1e0d3e88ca7b5fa8aa6df4b80` |
| `android_instrumentation/04_platform_crypto_instrumentation.log` | 1682 | `b54c57e3eddff081e8d3c9a9932eb9f074b73c9cc7bee941d57b5ef53d2a3285` |
| `android_instrumentation/05_platform_backup_full_instrumentation.log` | 32586 | `bedbaddb4036b1c77c1e3529e6a0fb70276ccd8585abdce8387b33a75dd34efb` |
| `android_instrumentation/06_platform_backup_retest_cancellation.log` | 2396 | `1029ec4059e55a16cc1ad564547a5f3a38638bae9a52dbf13f1f9aea853013dc` |
| `android_instrumentation/07_platform_media_instrumentation.log` | 1572 | `627b7aad88707843d8872f373b2614135e651cd68944d68c2a0e5d5bc8ae725e` |
| `android_instrumentation/08_feature_conversation_instrumentation.log` | 3689 | `c39304fddccd926b344a8d81087c517e24b52f8720fdd2d260a48bb075d0478e` |
| `build_and_lint/gradle_assemble_lint.log` | 84758 | `7efa451388487988d4838759d17de20c40f830645eb2421c09652e3f8061fee5` |
| `jvm_test_results/app_TEST-dev.quietinbox.reminders.ReminderSchedulerTest.xml` | 965 | `5132edbb5315952086b896bb30ab85feecc3e5b203e5b57d5b0aea7c6f05c257` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.analytics.ActivityAnalyticsTest.xml` | 1294 | `15a010d7a978f3e1dbb2ed4feb3db460e4b602ca2002fa14d4d2e5ead8c8a092` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.analytics.InsightsTest.xml` | 4443 | `6c8e82184257535ded67c9219573f9ead84e3744a73e4436c74159db3f775507` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.designsystem.components.MonogramTest.xml` | 1148 | `79bb2b46faebbda12daf23aabe580a118a2c6abeff4156778a91309ef646a6bd` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.designsystem.components.TimeFormatTest.xml` | 651 | `2d77273a34e68e42a4a1247eccdbf41e1768135ec484efca431aa9f24e2aeb39` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.identity.IdentityResolverTest.xml` | 1035 | `249ee8418552a05f4ffcd19bbf2a7348ec4154b0300e2737fa2f927dcc2b9926` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.model.SearchNormalizerTest.xml` | 1230 | `5f82421949bc9d0057a83ff159d7680f003652641b5db7927111039b0b2b2041` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.model.SourceEvidenceTest.xml` | 3910 | `6c864c2e343bc97bbc29fbedf56fd240384b37b21695819e17afeead701d2592` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.parser.StandardParserTest.xml` | 2191 | `d0c39a25acd7ed9063ac09b95de3fa69ec8d963670afbe2feeeccd7477e14a2f` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.reconcile.ReconcilerAmbiguousKeepTest.xml` | 737 | `afa85dce6cf5f43c2acedcfc4e5de8d227d68a87f3c79ed2bb8917926a886b52` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.reconcile.ReconcilerIdAlignmentTest.xml` | 735 | `9987edcfb7cfdc7d6e5996b633a511d86a113f6d2b9f3e328119dcda82d7e95b` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.reconcile.ReconcilerPropertyTest.xml` | 681 | `6503e5bed0347c72aca5bae8193057d798628e8bfad69c80dd7f9f6af30d419d` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.reconcile.ReconcilerResyncTest.xml` | 531 | `7fafaf3338cfa47650ac9b534b881e8ad716ecbd24c7bfe8ed16b4366bf9aa2c` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.reconcile.ReconcilerReviewFixesTest.xml` | 872 | `e2f54a6ffadad2b53084dd091b8459330b6cae2e568249430a0d19cc8f6da6ef` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.reconcile.ReconcilerTest.xml` | 1982 | `0c80968b1de575debd18f401ee26459389d21bed5f9a4f1ff13847a1fb714a6b` |
| `jvm_test_results/core_TEST-dev.quietinbox.core.reconcile.ReconcilerWindowKeptTest.xml` | 519 | `fead98c9ad911f028ea49e5adff4137aa39fa491cacd40760a258aaec375167e` |
| `jvm_test_results/feature_TEST-dev.quietinbox.feature.analytics.AnalyticsViewModelTest.xml` | 1798 | `72807851f64346ed6a8d4b91687af796de53ff2904a1875c56ee4853fd21604b` |
| `jvm_test_results/feature_TEST-dev.quietinbox.feature.conversation.ConversationViewModelTest.xml` | 535 | `d41c8a1eeffdc168440d0adc08315f45cc122e42e48eccb8e94b295d32a8d466` |
| `jvm_test_results/feature_TEST-dev.quietinbox.feature.health.HealthViewModelTest.xml` | 1813 | `db6f58d7c5c84623fa5a3c2bf03826db20e2315d7f52001cb7b2bae922cc01cb` |
| `jvm_test_results/feature_TEST-dev.quietinbox.feature.onboarding.OnboardingViewModelTest.xml` | 1566 | `ffc79c39c664d21eaa9c1a18bbbeb87ebbbdd6dddad0f90c6d4a51cde8d60e54` |
| `jvm_test_results/feature_TEST-dev.quietinbox.feature.search.SearchViewModelTest.xml` | 2525 | `b4ce9bd2a76de6486ff8231849af8e7080e1da6fd95e749c66b83c67ff66dedc` |
| `jvm_test_results/gradle_test_stdout.log` | 46532 | `42315a3b27878d022cd41c1b22931d2413c5724ad7ea12f0ff3a2b2abf5faa74` |
| `jvm_test_results/parsers_TEST-dev.quietinbox.parsers.apps.AppParsersRegistryTest.xml` | 978 | `193920c1e17c4cce70207515ad6ec6775b8e3eaaf0a6a32ea0159a7e9d55e05a` |
| `jvm_test_results/parsers_TEST-dev.quietinbox.parsers.apps.InstagramParserTest.xml` | 1578 | `c8008a36a9b478ea3cba155820ec8a9ac2da399ddfcaa3695b2b3c4a2a1413dd` |
| `jvm_test_results/parsers_TEST-dev.quietinbox.parsers.apps.LineParserTest.xml` | 1613 | `39bed0763a9eb9c9a96f9285ecb774d9717ef09d7f0de87bcc41a7255289925a` |
| `jvm_test_results/parsers_TEST-dev.quietinbox.parsers.apps.MessengerParserTest.xml` | 1554 | `167ec9a90015df598c517b31fcc2bc6cf21024d25ee64d5c619776233186c03a` |
| `jvm_test_results/parsers_TEST-dev.quietinbox.parsers.apps.TelegramParserTest.xml` | 1406 | `5a6b27079612640347529392eb2baf85ece50e5d9cfe70ff8a0be45b6cd056d5` |
| `jvm_test_results/parsers_TEST-dev.quietinbox.parsers.apps.WhatsAppParserTest.xml` | 2167 | `c0a230a185a18337fb0f64a706bc211e15d17cd58a10a404cd36d40c9eea6b73` |
| `jvm_test_results/platform_TEST-dev.quietinbox.platform.backup.BackupStagerTest.xml` | 3440 | `1311b5d3592f14b8a5ded6383ca25b8552d90adc9354b870a690bb9528b24976` |
| `jvm_test_results/platform_TEST-dev.quietinbox.platform.backup.HkdfTest.xml` | 677 | `8581ade4ad876ba98450cde2a72d63f7513302fd0d203c97f3a1dea6d3c22981` |
| `jvm_test_results/platform_TEST-dev.quietinbox.platform.capture.CaptureCoordinatorTest.xml` | 15790 | `2080ee133eabf5689c88cf8224dc75d1f56d09f4072688842b7eb28c4dcc174c` |
| `jvm_test_results/platform_TEST-dev.quietinbox.platform.crypto.RecoveryKeyCodecTest.xml` | 702 | `f206905e332d216719f34a06c14167f35c1e3e49859f7e1f0e05cd41701a1d4c` |
| `jvm_test_results/platform_TEST-dev.quietinbox.platform.media.MediaReadTest.xml` | 1861 | `830c9df4ba53f00bd83e75b6f658060074c4cd27ad9e82ee29ba31613b61da41` |
| `jvm_test_results/platform_TEST-dev.quietinbox.platform.storage.db.VaultMaintenanceTest.xml` | 1224 | `50312ca724d39ae94f0641f7b096d35e98abdd6413749cd609fb1e8131474694` |
| `jvm_test_results/platform_TEST-dev.quietinbox.platform.storage.repo.InboxVisibilityTest.xml` | 1048 | `2cab4231a97608cfe39da7e97ba73f9c24cd768cff0053544d7190cd9490f488` |
| `jvm_test_results/platform_TEST-dev.quietinbox.platform.storage.repo.SuppressionRuleTest.xml` | 1111 | `dbd45c0baf7d9bffeed2f2d58c47e82af37729b672c4ceff20316ab03353143b` |
| `jvm_test_results/platform_TEST-dev.quietinbox.platform.storage.repo.VaultRepositoryTest.xml` | 876 | `67d026d9571cf30f95491e482a1104404a97d4ad07a6c05f39091b1a868fd2c2` |
