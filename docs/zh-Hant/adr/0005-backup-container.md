> English: [../../adr/0005-backup-container.md](../../adr/0005-backup-container.md)

# ADR-0005：備份容器

日期：2026-09-06 · 狀態：accepted · 修訂：2026-12-24（兩邊用同一組上限）

## 格式

```
"QIBK" | version(1) | salt(16)              plaintext header, bound as associated data
Tink AES-256-GCM-HKDF streaming AEAD (1 MiB segments) over UTF-8 JSON lines:
  {"type":"manifest", formatVersion, schemaVersion, appVersion, createdAtEpochMs, expected counts}
  {"type":"source"|"conversation"|"message"|"revision"|"media"...}
  {"type":"end", actual counts}
```

金鑰：HKDF-SHA256（ikm = 256 位元的復原金鑰、salt、info = "quietinbox-backup-v1"）。復原金鑰會以
Crockford base32（13 × 4 個字元 + 4 個字元的檢查碼）顯示，而且是唯一的跨裝置密鑰；Keystore
金鑰絕不離開裝置。設定頁是「隨時可再顯示」而不是「只顯示一次」：只看過一次而抄錯的金鑰，要到真的
需要還原的那天才會被發現，而金庫本來就已經在裝置鎖後面。「刪除全部」會銷毀它，屆時用它做的每一份
備份都再也打不開——在這台裝置上也一樣，不只是換一台裝置。

## 匯入規則（計畫 §11）

所有內容都在記憶體中暫存（有界：每行 16 MiB、200 萬筆記錄、256 MiB 媒體），會驗證 `end` 記錄與兩組
計數，Tink 會驗證每一個分段與 EOF，之後才由一個 Room 交易套用合併（既有對話以 scope + 身分金鑰比對，
重複的指紋會略過，計數器重新計算）。任何失敗都會讓金庫維持原狀，並移除暫存期間寫入的媒體檔案。

匯出與還原用同一個計數器（`BackupMeter`，0.2.0 修訂）。還原最多容納 16,777,216 個字元的文字（約 23,000 則
訊息）和 256 MiB 圖片，而金庫可以放得更多。0.1.5 以前，這樣的備份會顯示「完成」，卻無法還原。現在仍然會寫出
檔案，因為檔案是完整的，之後的版本也許讀得了；但結果會說明這個版本無法還原，並請使用者留著舊手機。暫存時記憶體
不足也回答「太大」。上限沒有提高：0.3.0 會改成逐頁還原，直接去除原因（`docs/zh-Hant/PLAN-0.3.0.md`）。

備份和還原屬於整個行程，不屬於啟動它的頁面。離開頁面或 App 鎖定都不會中斷它們；「停止」和「刪除全部資料」才會。
沒有完成的匯出，只有在目標文件一開始是空的時候才會刪除它，否則會說明檔案不完整。行程被終止時留在快取裡的檔案，
會在下次啟動時移除。

## 刻意不做的事

不做壓縮（避免處理 zip bomb）、沒有密碼 KDF（P2）、不做部分／串流式套用。
