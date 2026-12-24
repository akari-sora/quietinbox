## What / 做了什麼

<!-- One paragraph, and the issue: Refs #N. 一段話說明，附上 issue：Refs #N。 -->

## Rules / 規則

- [ ] No network permission, and no library that brings one (`tools/check-permissions.sh` passes). 沒有網路權限，也沒有會帶入它的函式庫。
- [ ] Nothing acts on a notification: no reply, dismiss, mark as read or `PendingIntent`. 不對通知採取任何動作。
- [ ] No real notifications, decompiled code or material of other apps. 沒有真實通知、反編譯程式碼或其他 App 的素材。

## Evidence / 證據

- [ ] `./gradlew test :app:lintDebug`
- [ ] `python3 tools/check-strings.py` (new texts in all 15 languages / 新文字已加進全部 15 種語言)
- [ ] `python3 -m unittest discover -s tools/tests -p 'test_*.py'`
- [ ] Tests on an emulator, if storage, keys, backup or a screen changed. 動到儲存、金鑰、備份或畫面時，在模擬器上跑測試。
- [ ] Looked at on a device: every change a user can see. 使用者看得到的變更都在裝置上看過。
- [ ] Table changed: new schema version, migration and `MigrationTest`. 資料表有變：新的 schema 版本、migration 與 `MigrationTest`。
- [ ] Dependency changed: checksums (`docs/RELEASE.md`) and `NOTICE`. 相依套件有變：校驗碼與 `NOTICE`。
- [ ] `CHANGELOG.md`, and the documents that describe what changed, in both languages where both exist. 已更新 `CHANGELOG.md` 與相關文件；有雙語的兩邊都改。
