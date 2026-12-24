> 繁體中文：[docs/zh-Hant/adr/0003-keys-and-lock-modes.md](../zh-Hant/adr/0003-keys-and-lock-modes.md)

# ADR-0003: Key handling and lock modes

Date: 2026-09-06 · Status: accepted · Amended: 2026-12-24 (app lock, vault that did not open)

## Decision (plan §9, v1 continuous-capture mode)

- One AES-256-GCM key-encryption key in AndroidKeyStore (`dev.quietinbox.kek.v1`) with
  `setUserAuthenticationRequired(false)`, so the notification listener can write while the screen is
  locked. It only exists after the device's first unlock (credential-encrypted storage).
- Three per-installation random 32-byte secrets — database key, media key, recovery key — are stored
  only wrapped by the KEK, with the purpose bound as associated data so files cannot be swapped.
- The database key array handed to `SupportOpenHelperFactory` is **not** zeroed after opening:
  SQLCipher reuses it for every pooled WAL connection (zeroing it produced "file is not a database"
  on the second connection during device testing).
- Key failures surface as `VaultState.Locked(KeyFailure)`; the UI offers retry or an explicit reset, and
  the reset asks for the typed word. The app never deletes a vault it cannot open on its own.
- The app lock (BiometricPrompt) is a UI gate only and is described as such in Settings. No claim is
  made that decryption requires biometrics.

## App lock (amended for 0.2.0)

- **What is asked for.** `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`, but `BIOMETRIC_WEAK | DEVICE_CREDENTIAL`
  on API 28 and 29. androidx.biometric calls the first pair unsupported there, and up to 0.1.5 every
  "cannot ask" opened the app: on Android 9 and 10 the lock did nothing.
- **When it opens without asking.** Only when the phone has no screen lock at all
  (`KeyguardManager.isDeviceSecure`). The copies must not become unreachable, and there is nothing to
  hide from whoever holds an open phone. Settings says so under the switch, and the switch cannot be
  turned on without a screen lock. Every other error leaves the app locked with its Unlock button.
- **How long an absence may be.** 15 seconds, measured with `elapsedRealtime` in `LockState`, which is
  pure and tested without Android. The wall clock was used before: setting it back skipped the lock. The
  time spent on the PIN page is presence, not absence.
- **What a lock takes away.** Every page leaves the composition, so nothing of it is on the screen, in the
  accessibility tree or in the recent apps. The back stack, the saved state and the view models are held
  above that decision (`Pages`): 15 seconds in the file picker used to throw away the open conversation
  and cancel a running backup. **The price: text that was already decrypted stays in the memory of the
  process while the app is locked**, as it does in every app that is merely in the background. The lock is
  not a defence against somebody who reads the memory of the process; the recovery key is the exception
  and is dropped when its page leaves the screen.

## A vault that did not open (amended for 0.2.0)

Android documents some Keystore errors as temporary, and a full disk is no reason to blame a key. A
failure that may pass is tried again by itself after 5, 10, 20 and 40 seconds, then once per connection of
the listener and once per run of the retention worker; there is no endless timer. A key that is gone or
damaged is not retried. Each kind of failure has its own sentence, and the page shows the free space
(`VaultProblem`).

## Not decided here

High-security lock-vault mode (auth-bound key, capture paused while locked) and password-based
backups (Argon2id) stay P2 and need their own ADR and review.
