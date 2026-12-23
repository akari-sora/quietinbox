# Languages

> 繁體中文：[docs/zh-Hant/LANGUAGES.md](zh-Hant/LANGUAGES.md)

QuietInbox speaks 15 languages. They are translated in-house, from the English catalogue, with one
rule before all others: **say it the way the phone in the reader's hand already says it** ("notification
access", "battery", "backup" as in Android's own settings), and use plain words where the first version
used technical ones ("saved copies", not "durable commits").

No native speaker outside this project has reviewed the ten languages added in 0.2.0. A better word is
a welcome merge request, and needs no code: see *Correcting a word* below.

## What is translated

| Language | App strings | Play listing | How to address the reader |
| --- | --- | --- | --- |
| English | `values` | `en-US` | you |
| Indonesian | `values-in` | `id` | Anda |
| Vietnamese | `values-vi` | `vi` | bạn |
| Thai | `values-th` | `th` | คุณ, no ครับ/ค่ะ |
| Spanish | `values-es` | `es-ES` | tú, neutral between Spain and Latin America |
| Portuguese (Brazil) | `values-pt-rBR` | `pt-BR` | você |
| German | `values-de` | `de-DE` | du |
| French | `values-fr` | `fr-FR` | vous |
| Russian | `values-ru` | `ru-RU` | вы, lower case |
| Hindi | `values-hi` | `hi-IN` | आप |
| Arabic | `values-ar` | `ar` | masculine singular, Modern Standard; right to left |
| Chinese (Traditional) | `values-b+zh+Hant` | `zh-TW` | 你 |
| Chinese (Simplified) | `values-b+zh+Hans` | `zh-CN` | 你 |
| Japanese | `values-ja` | `ja-JP` | です・ます |
| Korean | `values-ko` | `ko-KR` | 해요/합니다 |

The app's strings are in `core/designsystem`; the words of the readable export are in
`platform/backup` and those of the test notification and the reminder in `platform/capture`, because
those modules write text without a screen.

## The words that have to stay the same

One idea, one word, in every screen and in the store text.

| | Capture (page) | Inbox | (saved) copy | vault | recovery key | gap | possible repeat | notification access |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| id | Pencatatan | Kotak masuk | salinan | brankas | kunci pemulihan | celah | mungkin ganda | akses notifikasi |
| vi | Trạng thái ghi | Hộp thư | bản lưu | kho | khóa khôi phục | gián đoạn | có thể trùng | quyền truy cập thông báo |
| th | การบันทึก | กล่องข้อความ | สำเนา | คลังนิรภัย | กุญแจกู้คืน | ช่วงที่ขาดหาย | อาจซ้ำ | การเข้าถึงการแจ้งเตือน |
| es | Registro | Bandeja de entrada; in the bar "Bandeja" | copia | almacén cifrado | clave de recuperación | hueco | posible repetición | acceso a las notificaciones |
| pt-BR | Registro | Caixa de entrada; in the bar "Entrada" | cópia | cofre | chave de recuperação | lacuna | possível repetição | acesso às notificações |
| de | Erfassung | Eingang | Kopie | Tresor | Wiederherstellungsschlüssel | Lücke | mögliche Wiederholung | Benachrichtigungszugriff |
| fr | Capture | Boîte de réception; in the bar "Réception" | copie | coffre | clé de récupération | interruption | doublon possible | accès aux notifications |
| ru | Запись | Входящие | копия | хранилище | ключ восстановления | пропуск | возможный повтор | доступ к уведомлениям |
| hi | कैप्चर | इनबॉक्स | कॉपी | तिजोरी | रिकवरी कुंजी | छूटा हुआ समय | शायद दोहराया गया | सूचनाओं का ऐक्सेस |
| ar | الالتقاط | الوارد | نسخة | الخزنة | مفتاح الاسترداد | فجوة | تكرار محتمل | الوصول إلى الإشعارات |
| zh-Hant | 記錄 | 收件匣 | 副本 | 金庫 | 復原金鑰 | 中斷 | 可能重複 | 通知存取權 |
| zh-Hans | 记录 | 收件箱 | 副本 | 保险库 | 恢复密钥 | 中断 | 可能重复 | 通知使用权 |
| ja | 記録 | 受信トレイ | コピー | 保管庫 | 復旧キー | 抜け | 重複の可能性 | 通知へのアクセス |
| ko | 기록 | 알림함 | 사본 | 보관소 | 복구 키 | 누락 구간 | 중복 가능성 | 알림 액세스 |

"QuietInbox", app names and version numbers are never translated. Never write "read", "unread" or
"sent": the app only knows what it was shown (`viewed here`, `possible repeat`, `time from the app`).

## Plurals

The build wants exactly the forms a language uses, no more and no fewer (CLDR): one form for
Indonesian, Vietnamese, Thai, Chinese, Japanese and Korean; *one/other* for English and German;
*one/many/other* for Spanish, Portuguese and French; *one/few/many/other* for Russian; *one/other* for
Hindi, where 0 is *one*; all six for Arabic, which writes zero, one and two without the digit ("نسختان").

## Length

Android has no way to say "this must be short", so `tools/check-strings.py` does (`MAX_LENGTH`): 16
characters for the five places of the navigation, 24 for a button, 18 for a tab or a chip. The bar's
labels shrink before they are cut (`NavigationLabel` in `MainNavigation.kt`), down to 9 dp.

## Choosing the language

Settings → Language lists all 15 by their own names. On Android 13 and later the choice is the system's
per-app language (Settings → Apps → QuietInbox → Language shows the same one); on Android 8 to 12 the
app keeps it itself (`AppLanguage`) and applies it when a screen is created. The reminder, the test
notification and the readable export use it too. Dates, times and numbers follow it, never the
language of the device.

Google Play splits a bundle by language and installs only the phone's own. `app/build.gradle.kts` turns
that off (`bundle { language { enableSplit = false } }`), otherwise the choice inside the app would show
English; `tools/check-strings.py` fails without that line.

## What the search ignores

Capitals, accents and vowel marks: "reuniao" finds "reunião", "cuoc hop" finds "cuộc họp", an Arabic
text is found with or without its marks, and with any of the forms of alif. A curly apostrophe is the
straight one, œ is oe and æ is ae; Russian й is a letter of its own and not и with a mark. Thai has no
spaces, so it is found by any two letters, like Chinese (`SearchNormalizer`).

## Names that belong to Android

Where a step says "open App info" or "Allow restricted settings", the words must be the ones on the
reader's phone, not a good translation of ours. They were compared on 2026-12-24 with the strings of the
Settings app in the API 36 emulator image; in twelve of fifteen languages at least one name differed. To
check again:

    adb pull "$(adb shell pm path com.android.settings | sed 's/package://' | tr -d '\r')" Settings.apk
    aapt2 dump resources Settings.apk | grep -A90 'string/app_restricted_settings_lockscreen_title'

Other useful keys: `blocked_by_restricted_settings_title`, `application_info_label`, `special_access`,
`manager_battery_usage_unrestricted_title`, `lock_screen_notifs_redact`. The makers' own pages (Samsung,
Xiaomi and the others) are not in that image; their steps end with "names may differ a little".

## Correcting a word

1. Change it in the language's `strings.xml`, and in the table above if it is one of those.
2. `python3 tools/check-strings.py` — names, placeholders, plurals, lengths, store limits.
3. Look at it: `tools/demo-screenshots.sh <emulator> <store-locale> <dir>`, also with
   `FONT_SCALE=1.3` and `2.0`.

## Adding a language

`tools/check-strings.py` fails until every one of these has it:

- `values-<lang>` in `core/designsystem`, `platform/backup` and `platform/capture`;
- `AppLanguage.CHOICES`, `app/src/main/res/xml/locales_config.xml` and `localeFilters` in
  `app/build.gradle.kts`;
- `PLURALS` and `STORE` in the checker itself, and `fastlane/metadata/android/<locale>/` with a title
  (30), a short text (80), a full text (4000) and the changelog of the current version (500).

Then, by hand: the wording that hides a message in `LocalizedPhrases` (Android's own sentence is in
AOSP, `redacted_notification_message`), the demo conversations in `DemoWords`, one line in
`tools/demo-screenshots.sh`, and the tables here.
