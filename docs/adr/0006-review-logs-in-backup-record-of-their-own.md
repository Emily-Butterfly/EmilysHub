# Review logs travel in a backup record of their own, outside the 20 MB content limit

Both **Sprachen** (`card_reviews`) and **Lernen** (`lern_protokoll`) append a row on every answered `Teilfrage`, so
these logs grow linearly over years of daily practice (~2–3 MB of JSON per year at 150 answers/day). Instead of keeping
them inside the main database's single JSON backup record, which is capped at `BackupFile.MAX_BYTES` (20 MB), backups
carry the review logs in a separate authenticated record of their own, just as the Tracking and Dokumentation islands
already have records outside that cap.

## Considered Options

- **Keep review logs inside the main content JSON**: simpler backup writer and reader, but after 4–6 years of active
  language and medical study alongside lesson notes, nightly backups would fail with `TooLarge`.
- **Prune or aggregate old review logs**: keeps size bounded, but destroys the raw history needed for `py-fsrs`
  parameter fitting, `fehler_zaehler` export, and re-running FSRS scheduling.

## Consequences

- Nightly and manual backups never break from long-term study history, and `BackupContent` stays well below 20 MB.
- `BackupMigration` must continue reading older backups where `card_reviews` still lived inside the main content JSON,
  while new backups write both `card_reviews` and `lern_protokoll` into the dedicated review-log record (with its own
  explicit size bound and streaming/chunking guard).
