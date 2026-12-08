# Importing a backup

The app's plain `.pennywisebackup` (v1.x). Encrypted cloud backups (`.pwenc`) aren't read.

- `src/server/import/parse.ts` is the allowlist: a field it doesn't name is never stored. SMS text
  (`smsBody`, `smsSender`, `smsSource`, a card's `lastBalanceSource`), notifications, chats, rules,
  receipts, webhooks, people's names on loans and most settings are dropped. Loan shares keep only
  their transaction, loan and amount (they find a forgiven loan's first row). Transaction
  descriptions, references, group notes and account notes are kept.
- An import replaces everything in one database transaction. If it fails, nothing changes.
- Rows that can't be read are left out and counted on the Import page.
- The file is read in memory (up to 128 MB) and never written or logged. Errors log a code only.
- The phone's older "hidden accounts" list isn't in backups; the per-account hidden flag is.
