# 語言

> English: [docs/LANGUAGES.md](../LANGUAGES.md)。各語言的用語對照表只放在英文版，避免兩份不一致。

靜讀有 15 種語言：英文、印尼文、越南文、泰文、西班牙文、巴西葡萄牙文、德文、法文、俄文、印地文、
阿拉伯文、繁體中文、簡體中文、日文、韓文。全部由專案內部從英文翻譯，第一條規則是：**用讀者手機上
已經在用的說法**（例如「通知存取權」照 Android 設定的寫法），能用日常用語就不用技術詞。

0.2.0 新增的十種語言還沒有外部母語者審過。歡迎直接改字，不需要寫程式。

## 修正用字

1. 改該語言的 `strings.xml`；如果是對照表裡的詞，表也要改。
2. 執行 `python3 tools/check-strings.py`：檢查名稱、佔位符、複數形、長度與商店字數。
3. 實際看畫面：`tools/demo-screenshots.sh <模擬器> <商店語言> <資料夾>`，再加 `FONT_SCALE=1.3` 與 `2.0` 各看一次。

步驟裡提到 Android 自己的頁面或按鈕時，要用手機上實際顯示的字，不是我們自己翻的。核對方法寫在英文版
「Names that belong to Android」（2026-12-24 用 API 36 映像檔的「設定」App 核對過）。

## 新增語言

以下缺一項，`tools/check-strings.py` 就會失敗：

- `core/designsystem`、`platform/backup`、`platform/capture` 三處的 `values-<語言>`；
- `AppLanguage.CHOICES`、`app/src/main/res/xml/locales_config.xml`、`app/build.gradle.kts` 的 `localeFilters`；
- 檢查工具裡的 `PLURALS` 與 `STORE`，以及 `fastlane/metadata/android/<語言>/` 的標題（30）、短文（80）、
  完整說明（4000）和目前版本的更新說明（500）。

另外手動補上：`LocalizedPhrases`（來源 App 隱藏訊息時的字句）、`DemoWords`（示範對話）、
`tools/demo-screenshots.sh` 的一行，以及英文版的對照表。

## 選擇語言

設定 → 語言，以各語言自己的名稱列出。Android 13 以上用的是系統的「個別 App 語言」；Android 8 到 12
由 App 自己記住（`AppLanguage`）。提醒、測試通知與可閱讀的匯出也用同一個語言，日期與數字跟著它走。

Google Play 預設依語言拆分安裝檔，只給手機自己的語言。`app/build.gradle.kts` 關掉了這件事
（`bundle { language { enableSplit = false } }`），否則在 App 內選的語言會顯示成英文；少了這行，
`tools/check-strings.py` 會失敗。
