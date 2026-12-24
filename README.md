# QuietInbox／靜讀

**An Android app that saves an encrypted copy of your chat notifications on your phone, so you can read them
later without opening the chat. It has no internet permission.**

[繁體中文](#繁體中文) · [Install](#install) · [Build it yourself](docs/BUILDING.md) · [Privacy policy](PRIVACY.md) · [Changes](CHANGELOG.md)

<p align="center">
  <img src="docs/screenshots/phone/en-US/1_inbox.png" width="180" alt="Inbox: conversations, and whether notifications are being saved">
  <img src="docs/screenshots/phone/en-US/2_conversation.png" width="180" alt="One conversation">
  <img src="docs/screenshots/phone/en-US/4_activity.png" width="180" alt="Activity: when messages came">
  <img src="docs/screenshots/phone/en-US/5_capture.png" width="180" alt="Capture: the state of the connection">
</p>

<p align="center"><sub>All conversations in the pictures are made up. <a href="docs/screenshots/phone/">More pictures</a>.</sub></p>

## Who it is for

- You want to read a message without the sender seeing that you have read it.
- You want to search what your chat apps showed you, in one place that stays on your phone.
- You want to be able to check such promises instead of believing them.

## What it does

- **Saves** the text, sender and time of notifications from the apps you choose: LINE, WhatsApp, Telegram,
  Instagram, Messenger or any other app that sends notifications. Images only if you switch that on.
- **Finds** messages in all copies, in one conversation or between two dates.
- **Tells you whether it is working.** The inbox says when the last copy came. Times when it knows that it could not
  save are shown as gaps, and a message that may be there twice is marked "possible repeat".
- **Deletes** copies after 30 days, or after 1 to 365 days if you change it.
- **Backs up** to an encrypted file that only your recovery key opens. It can also write a web page or a table for
  other programs; that file is not encrypted, and the app says so first.
- Counts when messages came, can lock itself with your screen lock, and speaks [15 languages](docs/LANGUAGES.md).

## What it does not do

- It never replies, dismisses a notification or marks anything as read. The chat app opens only when you ask for it.
- It cannot save what no notification showed: muted chats, hidden previews, a chat that was open on the screen,
  messages from before you installed it. Nobody can say how many are missing, and the app does not guess.
- LINE, WhatsApp, Telegram, Instagram and Messenger were tested with **made-up notifications only**, not with the
  real apps ([details](docs/COMPATIBILITY.md)).
- There is no sync, no cloud and no automatic backup. A very large backup can be written but not restored yet; the
  app says so ([limits](docs/adr/0005-backup-container.md)).

The full list of what is done, untested and missing is in [docs/SCOPE.md](docs/SCOPE.md).

## Install

Android 8.0 or later.

| | Price | |
| --- | --- | --- |
| [GitLab Releases](https://gitlab.com/aa22396584/quietinbox/-/releases/permalink/latest) | free | An APK file, with its checksum on the release page. The app has no network, so it **cannot tell you about a new version**. |
| [Google Play](https://play.google.com/store/apps/details?id=dev.quietinbox.app) | paid once | The same features, with automatic updates. |

Choose one: the two are signed differently, so neither can update the other. No subscription, no ads, nothing locked
([why](docs/adr/0006-distribution-and-monetisation.md)).

On Android 13 or later, Android may refuse notification access to an app installed from a file. Open App info, tap
the menu, choose "Allow restricted settings" and try again.

## Permissions and privacy

This is every permission in the finished app:

| Permission | What for |
| --- | --- |
| Notification access (you give it in Android's settings) | To read the notifications of the apps you choose. You can take it back at any time. |
| `POST_NOTIFICATIONS` | The test notification and the reminders you switch on. |
| `USE_BIOMETRIC`, `USE_FINGERPRINT` | "Lock the app". Android does the check. |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` | Added by Android's WorkManager library, which runs the reminders and deletes old copies. |
| `dev.quietinbox.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | The app's own, added by AndroidX: it keeps other apps from sending signals to QuietInbox. |

`INTERNET` is not among them, so the app cannot send anything anywhere. You need not believe this. With the Android
SDK installed, ask the file itself:

```bash
aapt2 dump permissions quietinbox.apk
```

Copies are in a database encrypted with SQLCipher (AES-256); the key is made on your phone and protected by the
Android Keystore. There are no accounts, no analytics and no crash reports. Everything else is in the
[privacy policy](PRIVACY.md).

## Build it

You need JDK 17 and the Android SDK, but no key and no account:

```bash
git clone https://gitlab.com/aa22396584/quietinbox.git
cd quietinbox
./gradlew test :app:assembleDebug
```

[docs/BUILDING.md](docs/BUILDING.md) starts from an empty computer and says what to do when it fails.

## Report a fault

[Open an issue](https://gitlab.com/aa22396584/quietinbox/-/work_items) (GitLab account needed) or write to
<aa22396584@gmail.com>. Say which version, phone and Android version, and what you did. **Never send a real
notification, a picture of a real chat, a backup or your recovery key.** Security problems: [SECURITY.md](SECURITY.md).

A better word in your language is as welcome as code: [CONTRIBUTING.md](CONTRIBUTING.md). How it works inside:
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). What may come next: [docs/PLAN-0.3.0.md](docs/PLAN-0.3.0.md).
You can also [support the work](https://buymeacoffee.com/iml1s); nothing in the app asks for it.

## Licence

[GPL-3.0-or-later](LICENSE). The libraries in the app and their licences: [NOTICE](NOTICE). QuietInbox is not
connected with the messaging apps named here.

---

## 繁體中文

**靜讀是一個 Android App：把聊天通知的加密副本存在你的手機裡，之後不用打開聊天室也能讀。它沒有網路權限。**

[安裝](#安裝) · [自行建置](docs/zh-Hant/BUILDING.md) · [隱私權政策](docs/zh-Hant/PRIVACY.md) · [變更紀錄（英文）](CHANGELOG.md)

<p align="center">
  <img src="docs/screenshots/phone/zh-TW/1_inbox.png" width="180" alt="收件匣：對話，以及通知是否正在保存">
  <img src="docs/screenshots/phone/zh-TW/2_conversation.png" width="180" alt="單一對話">
  <img src="docs/screenshots/phone/zh-TW/4_activity.png" width="180" alt="活動：訊息什麼時候來">
  <img src="docs/screenshots/phone/zh-TW/5_capture.png" width="180" alt="記錄：連線狀態">
</p>

<p align="center"><sub>圖中的對話全是虛構的。<a href="docs/screenshots/phone/">更多圖片</a>。</sub></p>

### 適合誰

- 想讀訊息，但不想讓對方看到已讀。
- 想在同一個地方搜尋各個聊天 App 顯示過的內容，而且資料只留在手機裡。
- 想要能自己查證的承諾，而不是只能相信。

### 它做什麼

- **保存**你選擇的 App 的通知：文字、發送者和時間。可以是 LINE、WhatsApp、Telegram、Instagram、Messenger，
  或任何會發通知的 App。圖片要你開啟才會保存。
- **搜尋**全部副本、單一對話，或兩個日期之間。
- **告訴你它有沒有在運作。** 收件匣會顯示最後一份副本的時間。它知道自己無法保存的時段會標成中斷，可能重複的訊息會標「可能重複」。
- **自動刪除**超過 30 天的副本；天數可以改成 1 到 365 天。
- **備份**成加密檔案，只有你的復原金鑰能打開。也可以匯出網頁或表格給其他程式看；那個檔案沒有加密，App 會先說明。
- 統計訊息什麼時候來、可以用螢幕鎖鎖住 App，並支援 [15 種語言](docs/zh-Hant/LANGUAGES.md)。

### 它不做什麼

- 絕不回覆、不清除通知、不標成已讀。只有你要求時才會打開聊天 App。
- 通知沒有顯示的內容就無法保存：靜音的聊天室、被隱藏的預覽、正開在畫面上的聊天室，以及安裝之前的訊息。
  漏了多少沒有人知道，App 也不會亂猜。
- LINE、WhatsApp、Telegram、Instagram、Messenger **只用虛構的通知測過**，沒有用真正的 App 測過
  （[說明](docs/zh-Hant/COMPATIBILITY.md)）。
- 沒有同步、沒有雲端、沒有自動備份。非常大的備份可以寫出來，但目前還無法還原，App 會說明
  （[上限](docs/zh-Hant/adr/0005-backup-container.md)）。

哪些已完成、未測試、還沒做，完整清單在 [docs/zh-Hant/SCOPE.md](docs/zh-Hant/SCOPE.md)。

### 安裝

需要 Android 8.0 以上。

| | 價格 | |
| --- | --- | --- |
| [GitLab Releases](https://gitlab.com/aa22396584/quietinbox/-/releases/permalink/latest) | 免費 | APK 檔案，校驗碼在發布頁。App 沒有網路，所以**有新版時無法通知你**。 |
| [Google Play](https://play.google.com/store/apps/details?id=dev.quietinbox.app) | 付費一次 | 功能相同，會自動更新。 |

請擇一使用：兩邊簽章不同，無法互相更新。沒有訂閱、沒有廣告、沒有鎖住的功能
（[原因](docs/zh-Hant/adr/0006-distribution-and-monetisation.md)）。

Android 13 以上可能會拒絕把通知存取權給從檔案安裝的 App。請打開「應用程式資訊」，點選單，選「解除受限制的設定」
（有的手機寫「允許受限制的設定」），再試一次。

### 權限與隱私

完成的 App 裡，全部的權限就是這些：

| 權限 | 用途 |
| --- | --- |
| 通知存取權（由你在 Android 設定裡開啟） | 讀取你選擇的 App 的通知。隨時可以收回。 |
| `POST_NOTIFICATIONS` | 測試通知，以及你開啟的提醒。 |
| `USE_BIOMETRIC`、`USE_FINGERPRINT` | 「鎖定 App」。由 Android 負責驗證。 |
| `WAKE_LOCK`、`RECEIVE_BOOT_COMPLETED`、`FOREGROUND_SERVICE` | 由 Android 的 WorkManager 函式庫加入，用來執行提醒和刪除舊副本。 |
| `dev.quietinbox.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | App 自己的權限，由 AndroidX 加入：不讓其他 App 對靜讀送出訊號。 |

裡面沒有 `INTERNET`，所以 App 無法把任何東西送出去。你不必相信這句話；裝了 Android SDK 就可以直接問檔案：

```bash
aapt2 dump permissions quietinbox.apk
```

副本存在用 SQLCipher（AES-256）加密的資料庫裡；金鑰在你的手機上產生，由 Android Keystore 保護。沒有帳號、
沒有使用分析、沒有當機回報。其他細節見[隱私權政策](docs/zh-Hant/PRIVACY.md)。

### 自行建置

需要 JDK 17 和 Android SDK，不需要金鑰，也不需要帳號：

```bash
git clone https://gitlab.com/aa22396584/quietinbox.git
cd quietinbox
./gradlew test :app:assembleDebug
```

[docs/zh-Hant/BUILDING.md](docs/zh-Hant/BUILDING.md) 從一台空的電腦開始說明，也列出失敗時該怎麼辦。

### 回報問題

[開 issue](https://gitlab.com/aa22396584/quietinbox/-/work_items)（需要 GitLab 帳號），或寄信到
<aa22396584@gmail.com>。請寫下版本、手機型號、Android 版本，以及你做了什麼。**請勿傳送真實的通知、真實聊天的截圖、
備份檔或復原金鑰。** 安全問題請見 [SECURITY.md](docs/zh-Hant/SECURITY.md)。

幫你的語言改一個更好的詞，和寫程式一樣歡迎：[貢獻指南](docs/zh-Hant/CONTRIBUTING.md)。內部怎麼運作：
[docs/zh-Hant/ARCHITECTURE.md](docs/zh-Hant/ARCHITECTURE.md)。接下來可能做什麼：
[docs/zh-Hant/PLAN-0.3.0.md](docs/zh-Hant/PLAN-0.3.0.md)。也可以[支持開發](https://buymeacoffee.com/iml1s)；
App 裡不會出現任何贊助請求。

### 授權

[GPL-3.0-or-later](LICENSE)。App 使用的函式庫與授權見 [NOTICE](NOTICE)。靜讀與上面提到的通訊 App 沒有任何關係。
