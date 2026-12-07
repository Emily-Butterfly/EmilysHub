# Lernbilder stay in the Ablage inside every single-file backup, capped at 25 MB and 500 files

Card images for **Lernen** (Etappe 8; Etappen 1–7 ship image-free) are stored encrypted in the **Ablage** via a
normalized `lern_bilder (id, sha256 UNIQUE, source_sha256, file UNIQUE, bytes)` table where each row owns one random
UUID `.att` file in `Vault` (keeping `Vault`'s 1:1 ownership invariant and `AttachmentStore`'s filename-bound AES-GCM
AAD intact while allowing multiple cards to deduplicate by `bild_id`). Every image is flattened onto a white background
(so transparent anatomy PNGs remain legible in the dark purple theme) and encoded uniformly as `WEBP_LOSSY` (q75–80,
max. 1200 px long edge, pixel-bomb guarded in `Photos`). Storage is bounded by a combined cap of **25 MB total, at most
500 Lernbilder, and at most 512 KB per image** (~250–400 realistic anatomy plates), and every **Lernbild** travels in
every nightly and manual single-file backup (`BackupFile` format 3).

## Considered Options

- **Omit Lernbilder from nightly backups (or offer a toggle)**: breaks "every backup restores everything" (SPEC §10),
  causes `Vault.takeAside()` to delete intact local images on same-device restore, leaves `Vault.readableOnly()`
  dropping references on the next backup, and strands FSRS rounds on imageless cards.
- **Shared encrypted media pool beside the 7 nightly backups**: breaks single-file backup/copy, fails Android's
  single-file `ACTION_OPEN_DOCUMENT` restore permission model, conflicts with backup password changes (#111), makes
  garbage collection across manual and nightly backups fragile, and leaks file counts/hashes in SAF.
- **Vector-only SVG → Canvas path JSON**: real OpenStax/Wikimedia anatomy SVGs rely on embedded bitmaps, gradients,
  clips, nested transforms, and font-sensitive text labels (text-to-path JSON reaches 150–400 KB, larger than WebP),
  and excludes phone sketches and existing Anki Image Occlusion decks.
- **Smart codec using `WEBP_LOSSLESS` for line art**: real anatomy graphics (anti-aliasing, shading) and phone sketches
  (sensor noise) inflate `WEBP_LOSSLESS` to 5×–20× the size of `WEBP_LOSSY`.

## Consequences

- Single-file self-contained backups, password rotation (#111), `DataRescue`, and zero new Android dependencies remain
  intact; worst-case backup folder growth across 7 nightly copies is bounded to ~175 MB (200 MB peak before rotation),
  and ~25 MB/night if the backup folder is cloud-synced.
- Once shipped, the 25 MB / 500-file caps may only be raised, never lowered, so older backups stay restorable.
- `Vault.readableOnly()` must null out dependent `bild_id` foreign keys if an image file is unreadable on export so
  `PRAGMA foreign_key_check` never rejects a backup as `Damaged`.
- Before large Ablage payloads ship, `BackupFile.writer()` wraps the SAF stream in `BufferedOutputStream` and
  `Backups.write()` avoids reading and decrypting each Ablage file twice; `.zip` image imports use strict 2-pass
  streaming with uncompressed byte caps and rollback cleanup.
