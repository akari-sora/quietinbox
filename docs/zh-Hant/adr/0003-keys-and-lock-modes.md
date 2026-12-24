> English: [../../adr/0003-keys-and-lock-modes.md](../../adr/0003-keys-and-lock-modes.md)

# ADR-0003：金鑰處理與鎖定模式

日期：2026-09-06 · 狀態：accepted · 修訂：2026-12-24（App 鎖、打不開的金庫）

## 決策（計畫 §9，v1 持續擷取模式）

- AndroidKeyStore 中有一把 AES-256-GCM 金鑰加密金鑰（`dev.quietinbox.kek.v1`），設定
  `setUserAuthenticationRequired(false)`，因此通知監聽器可以在螢幕鎖定時寫入。它只有在裝置首次解鎖之後
  才存在（credential-encrypted 儲存）。
- 三個每次安裝各自產生的 32 位元組隨機密鑰——資料庫金鑰、媒體金鑰、復原金鑰——只以 KEK 包裝後儲存，
  並把用途綁定為關聯資料，讓檔案無法被互換。
- 交給 `SupportOpenHelperFactory` 的資料庫金鑰陣列在開啟之後**不會**被歸零：
  SQLCipher 會在連線池中的每一條 WAL 連線重複使用它（裝置測試期間將它歸零，會在第二條連線上產生
  "file is not a database"）。
- 金鑰失敗會以 `VaultState.Locked(KeyFailure)` 呈現；介面提供重試或明確的重設，重設要先輸入指定的字。
  App 絕不會自行刪除它打不開的金庫。
- App 鎖（BiometricPrompt）只是介面閘門，設定中也是這樣描述。並未宣稱解密需要生物辨識。

## App 鎖（0.2.0 修訂）

- **用什麼驗證。** `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`，但 API 28 和 29 用
  `BIOMETRIC_WEAK | DEVICE_CREDENTIAL`。androidx.biometric 在那兩版把前一組視為不支援，而 0.1.5 以前只要
  「無法詢問」就直接開啟：在 Android 9 和 10 上，這個鎖等於沒有作用。
- **什麼時候不問就開。** 只有手機完全沒有螢幕鎖時（`KeyguardManager.isDeviceSecure`）。副本不能因此變得
  讀不到，而手機本來就沒鎖，也沒有什麼好遮的。設定頁會在開關下方說明，沒有螢幕鎖時也不能開啟這個開關。
  其他任何錯誤都維持鎖定，畫面上有「解鎖」按鈕。
- **可以離開多久。** 15 秒，以 `elapsedRealtime` 計算；判斷在 `LockState`，是純函式，不需要 Android 就能
  測試。以前用的是時鐘時間：把手機時間往回調就能跳過鎖定。停在 PIN 頁的時間算在場，不算離開。
- **鎖定時拿走什麼。** 所有頁面都離開 composition，所以畫面、無障礙樹和最近使用的 App 裡都沒有內容。返回
  堆疊、已存狀態和 view model 則放在這個判斷之上（`Pages`）：以前在檔案選擇器待超過 15 秒，就會丟掉開著的
  對話，並取消正在進行的備份。**代價是：App 鎖定時，已經解密的文字仍留在行程的記憶體裡**，和任何只是退到
  背景的 App 一樣。這個鎖不能防範讀取行程記憶體的人；復原金鑰是例外，它的頁面一離開畫面就會清掉。

## 打不開的金庫（0.2.0 修訂）

Android 的文件說明某些 Keystore 錯誤是暫時的，而空間滿了也不該怪金鑰。可能會過去的失敗會在 5、10、20、
40 秒後自動再試，之後是每次監聽器連線一次、每次保留期限 worker 執行一次；沒有無止境的計時器。金鑰消失或
損壞則不會重試。每一種失敗都有自己的說明，頁面也會顯示可用空間（`VaultProblem`）。

## 此處未決定的事項

高安全性的鎖定金庫模式（與驗證綁定的金鑰、鎖定期間暫停擷取）以及以密碼為基礎的備份（Argon2id）
仍屬 P2，需要各自的 ADR 與審查。
