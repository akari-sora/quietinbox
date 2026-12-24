<!-- Written by tools/release-texts.py. Change feature/settings/src/main/res/raw/privacy.md instead. -->
> 繁體中文：[docs/zh-Hant/PRIVACY.md](docs/zh-Hant/PRIVACY.md)

# Privacy policy

QuietInbox is an Android app that keeps an encrypted copy, on your phone, of what your messaging apps show as notifications. This policy says what the app reads, what it never does, where the copies are and how you delete them. It covers the app on Google Play and the free one on GitLab.

Last updated: 24 December 2026

## 1. Nothing is collected

- The app has no internet permission (INTERNET). It cannot send anything to the developer or to anyone else.
- There are no analytics, no ads, no crash reports, no accounts and no servers.
- The developer cannot see your notifications, your conversations, your contacts or how you use the app.

## 2. What the app reads on your phone

- Notifications: the text, the sender, the time and the title of notifications from the apps you switch on. For this you give it notification access in Android's settings, and you can take it back there at any time. It never reads the storage of other apps.
- Images in notifications: only while “Copy images from notifications” is on. QuietInbox downloads nothing. The app that sent the notification may load the image when it is read.
- The list of apps that can be opened: only to let you choose whose notifications to save.
- Permission to post notifications: only for the test notification and the reminders you switch on.
- Screen lock and fingerprint or face: only while “Lock the app” is on. Android does the check, and the app learns no more than whether it succeeded.

## 3. What the app never does

- It never acts on a notification: it does not reply, dismiss, mark as read or open anything in it. The chat app itself opens only when you ask for it.
- It takes no part in Android's automatic backup or in the transfer to a new phone.
- It never writes message text to a log. The diagnostics on your phone hold codes, counts and app names, and leave it only if you copy them.

## 4. Where the copies are

- In the app's private storage: a database encrypted with SQLCipher (AES-256), and encrypted images. The key is made on your phone and protected by the Android Keystore.
- Settings such as the theme and how long copies are kept are in the app's private storage too, without this encryption. They hold no messages.

## 5. What leaves your phone

Only what you move yourself:

- An encrypted backup that you export. It opens only with your recovery key.
- A readable copy that you export as a web page or a table (version 0.2.0 and later). This file is not encrypted: anyone who gets it can read it. The app says so before it writes the file.
- Text that you copy or share.

If you choose a cloud folder for a file, the provider of that folder receives it.

## 6. How long copies are kept

- Copies are deleted by themselves after the time you set: 30 days unless you change it, from 1 to 365 days. From version 0.2.0 on, a change also applies to the copies already saved, and the app asks first when a shorter time would delete some of them.
- You can delete single messages, whole conversations, the copies of one app, or everything with “Delete all data”, which destroys the keys as well. Removing the app deletes all of it.
- Deleted data can stay on the storage chip, still encrypted, until it is overwritten.
- Files that you exported stay where you put them until you delete them.

## 7. Children

The app is not made for children under 13. It collects no personal data from anyone.

## 8. Open source

QuietInbox is free software under GPL-3.0-or-later. Everything said here can be checked in the source code: https://gitlab.com/aa22396584/quietinbox

## 9. Contact

Developer: Yushang Lung (CB Studio)

Email: aa22396584@gmail.com

Questions and problems: https://gitlab.com/aa22396584/quietinbox/-/work_items
