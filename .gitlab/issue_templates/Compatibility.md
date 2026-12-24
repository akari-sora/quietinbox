<!--
One scenario of docs/TEST_MATRIX.md (T001, T004, T016, T017, T045) with one exact version of one app.
Use two test accounts whose owners agree, and made-up markers only. No real names, chat text,
pictures of chats, values of extras or account identifiers.
每張只填 docs/TEST_MATRIX.md 的一個情境、一個 App 的一個確切版本。只用兩個知情同意的測試帳號和虛構標記。
不得有真實姓名、聊天文字、聊天截圖、extras 的值或帳號識別碼。
-->

| | |
| --- | --- |
| Source app and package / 來源 App 與套件 | |
| Its versionCode / 其 versionCode | |
| Adapter and version / Adapter 與版本 (`docs/COMPATIBILITY.md`) | |
| QuietInbox version or commit / 靜讀版本或 commit | |
| Android version, maker, model / Android 版本、廠牌、型號 | |
| System language / 系統語言 | |
| Scenario / 情境 | |
| Notification shape / 通知形狀 (MessagingStyle, BigTextStyle, InboxStyle, summary only, unknown) | |

**Expected / 預期** (from the scenario, with what stays UNKNOWN / 取自情境，包含仍為 UNKNOWN 的部分)

**What the shade showed, and what QuietInbox saved / 通知列顯示了什麼、靜讀保存了什麼** (markers only / 只寫標記)

**Did the chat stay unread and the notification stay? / 聊天是否仍未讀、通知是否還在？** PASS / FAIL / UNKNOWN

**Result / 結果** REAL_DEVICE_PASSED (only with PASS above / 上一項須為 PASS) / PARTIAL / REGRESSED / BLOCKED

- [ ] This report holds made-up markers only. 本回報只含虛構標記。
