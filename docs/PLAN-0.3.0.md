# What comes next: 0.3.0

> 繁體中文：[docs/zh-Hant/PLAN-0.3.0.md](zh-Hant/PLAN-0.3.0.md)

Written 2026-12-24 from the audit that led to the repairs in 0.2.0. In order of effect for effort. Nothing
here is promised or started. Every item of 0.3.0 fits schema 4.

## Before it, in 0.2.1

- **An index on `summary_observation.eventId`.** The lookup of an earlier summary reads the whole table
  (`HealthDao.summary` in `Daos.kt`). It needs schema 5 with a migration: Room compares the indexes of a table with
  the declared ones after every migration, so an index made without one would stop the next upgrade.
- **A Stop button for the readable export.** The backup has one. Leaving the page does not stop the export since
  0.2.0, so nothing does, and into a slow cloud folder it can run for long.
- **The warnings of the parser by their names in the diagnostics.** Every one of them reads "Something in a
  notification had to be shortened" there, also a message that only sounds like a notice of the app.

## 0.3.0

| | What | Why | It works when |
| --- | --- | --- | --- |
| 1 | **First start offers the chat apps that are installed**, from a list with KakaoTalk, Zalo, WhatsApp Business, Signal, WeChat, Viber and Discord besides the five, and "Another app". The access page says what is saved and for how long. | Only five apps are listed, and nothing on these pages mentions the 30 days. | Without any of the five, a user chooses an app and sees its first copy without opening Capture. An unticked app stores nothing. |
| 2 | **A quiet notice when saving has stopped**: access off or vault locked at once, a lost connection after a second look 15 minutes later. "Reconnecting…" becomes a step that helps. | Nothing outside the app says it, and it is the most common complaint about apps of this kind. | Taking the access away brings one notice, giving it back removes it, and a healthy start brings none. |
| 3 | **Search finds people**, and a conversation shows where the new messages begin. "Mark as viewed" from the list. | Search reads message texts only: "Mia" finds nothing while Mia heads the inbox. A chat being read turns unviewed. | A one-letter title search, a message that arrives in the open chat and an own reply are tested. |
| 4 | **Gaps with a start and a cause**: phone restarted, app updated, closed by the system. "Got it" on the banner, and a line in the conversation where the gap was. | Two seconds of update and nine hours of night both read "unknown length". | A killed process on Android 11 or later gives a gap that starts within a minute of it. |
| 5 | **A store page people find**: the category word in the title, a first picture without warnings, a graphic that can be read. | No search for the category found the app. | Every picture opened in 15 languages; at least 4.5:1 on the graphic. |
| 6 | **Last copy per app** on the Capture page, and the names of the warnings in "Copy summary". | One app can be silent for weeks behind one global time. | Two sources, one silent: the rows differ. The summary holds no title and no text. |
| 7 | **Backups without a size limit**: checked first, then restored page by page in one transaction; with the gaps; the typed key taken over on a new phone; "Last backup: …". | 0.2.0 only warns that a file is too large (ADR-0005), and a restored history looks complete when it is not. | 50,000 messages, gaps and 300 MB of pictures survive export, wipe and restore; a kill in the middle leaves the vault as it was. |
| 8 | **A chat whose text Android hides is not stored twice** when it is shown again. | The stored window is lost, and Android's own App Lock will make this common. | [A, B, C], hidden, [A, B, C] gives three messages and one placeholder. |

Left out on purpose: keeping a conversation for ever and an index for the inbox query (both need schema 5);
automatic backups (after 7); a timed pause and a Quick Settings tile (first candidate after this list).

Before any of it: LINE and WhatsApp on a real phone with two consenting test accounts
(`docs/TEST_MATRIX.md`, T001, T004, T016, T017, T045). Nothing in this repository has been seen to work with
the real apps yet.
