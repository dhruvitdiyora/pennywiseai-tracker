# Importing a backup

The app's plain `.pennywisebackup` (v1.x). Encrypted cloud backups (`.pwenc`) aren't read.

- `src/server/import/parse.ts` is the allowlist for the pages' tables: a field it doesn't name never
  reaches them. SMS text
  (`smsBody`, `smsSender`, `smsSource`, a card's `lastBalanceSource`), notifications, chats, rules,
  receipts, webhooks, people's names on loans and most settings are dropped. Loan shares keep only
  their transaction, loan and amount (they find a forgiven loan's first row). Transaction
  descriptions, references, group notes and account notes are kept.
- The same import also stores the synced tables' whole rows in `sync_rows` (SMS text included; not the
  chat, bank notifications, webhooks, receipts, metadata or device-local settings), each with the stable
  id a phone's first sync gives it, so a phone paired later starts from them
  ([sync-protocol.md](sync-protocol.md), "Seeding from an import").
- Split groups and bills others paid (`people_groups`, `people_group_members`, `people_group_bills`,
  `borrowed_bills`, phone schema 77) are stored in `sync_rows` only, with the phone's keys
  ([sync-protocol.md](sync-protocol.md), "Ids"); the People and Groups pages read them from there, with
  `people`, `loans` (names included) and `loan_shares`. A backup imported before this change needs importing
  again for those pages.
- While a phone is paired, an import (and "Delete all data") is refused: "Sync is on; unpair your phone
  to import a file."
- An import replaces everything in one database transaction. If it fails, nothing changes.
- Rows that can't be read are left out and counted on the Import page.
- The file is read in memory (up to 128 MB) and never written or logged. Errors log a code only.
- The phone's older "hidden accounts" list isn't in backups; the per-account hidden flag is.
