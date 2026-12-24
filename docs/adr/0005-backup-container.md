> 繁體中文：[docs/zh-Hant/adr/0005-backup-container.md](../zh-Hant/adr/0005-backup-container.md)

# ADR-0005: Backup container

Date: 2026-09-06 · Status: accepted · Amended: 2026-12-24 (same limits on both sides)

## Format

```
"QIBK" | version(1) | salt(16)              plaintext header, bound as associated data
Tink AES-256-GCM-HKDF streaming AEAD (1 MiB segments) over UTF-8 JSON lines:
  {"type":"manifest", formatVersion, schemaVersion, appVersion, createdAtEpochMs, expected counts}
  {"type":"source"|"conversation"|"message"|"revision"|"media"...}
  {"type":"end", actual counts}
```

Key: HKDF-SHA256(ikm = 256-bit recovery key, salt, info = "quietinbox-backup-v1"). The recovery key
is shown as Crockford base32 (13 × 4 chars + 4-char checksum) and is the only cross-device secret;
Keystore keys never leave the device. Settings re-shows it on demand rather than once: a key seen
once and mistranscribed is only discovered on the day a restore is attempted, and the vault is
already behind the device lock. "Delete everything" destroys it, and every backup taken with it
becomes unreadable — on this device too, not only on another one.

## Import rules (plan §11)

Everything is staged in memory (bounded: 16 MiB per line, 2 M records, 256 MiB media), the `end`
record and both count sets are verified, Tink authenticates every segment and the EOF, and only then
one Room transaction applies the merge (existing conversations matched by scope + identity key,
duplicate fingerprints skipped, counters recomputed). Any failure leaves the vault untouched and
removes media files written during staging.

The export counts with the same meter as the restore (`BackupMeter`, amended for 0.2.0). Restore holds at
most 16,777,216 characters of text, which is about 23,000 messages, and 256 MiB of pictures, while the
vault may hold more. Up to 0.1.5 such a backup was reported as "Done" and could not be restored. It is
still written, because the file is complete and a later version may read it, but the result says that this
version cannot restore it and that the old phone should be kept. Running out of memory while staging is
answered as "too large" as well. The limits were not raised: 0.3.0 removes the cause by restoring page by
page (`docs/PLAN-0.3.0.md`).

A backup and a restore belong to the process, not to the page that started them. Leaving the page or the
app lock does not end them; "Stop" and "Delete all data" do. An export that did not finish deletes the
document it wrote to only if that was empty when the export began; otherwise it says the file is
incomplete. What a killed process left in the cache is removed at the next start.

## Deliberately not done

No compression (avoids zip-bomb handling), no password KDF (P2), no partial/streamed apply.
