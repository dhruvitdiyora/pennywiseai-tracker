# Web app: accounts, Google sign-in and two-way sync — plan

Status: draft, 2026-12-08. Split (shared groups) comes after this and builds on it.

## Decisions (user, 2026-12-08)

| Topic | Choice |
|---|---|
| Sync direction | Two-way now: the phone pushes, and edits made on the web flow back to the phone |
| Who can sign up | Invite only (one-time invite links made by the owner), like Pulse's invite mode |
| Storage | Readable on the server, everything included (SMS bodies too); the README says plainly that whoever runs the server can read the data |
| Sign-in | Google and email + password. The phone never signs in itself: it is paired from the web |
| Open source | The web app and the phone's sync client are open (tracker repo, `feature/cashiro-port`); only VM deploy files stay in the private `pennywise-web-vm` |

## Where things stand

- Web app: one owner, one stored copy of a backup; each upload replaces it all. 19 tables, none scoped by user.
- Phone: ~30 Room tables with auto-numbered `Long` ids. Only some have `updatedAt`; only transactions and
  unrecognised SMS have a deleted flag. Transactions also have a unique `transaction_hash`.

So sync needs (1) one id per row that both sides share, (2) a record of what changed on the phone, including
deletes, and (3) user-scoped storage on the server.

## Design

### Server
- Every data table gets `user_id`; the current owner's rows are moved to their user in a migration.
- Each row is keyed by `(user_id, table, sync_id)` where `sync_id` is a UUID. A server-wide counter
  (`rev`) is stamped on every write, and deletes are kept as tombstones, so a client asks "what changed since
  rev N".
- Conflicts: last write wins **per row**, by the time the change was made on its device; the server keeps
  the loser in a `sync_conflicts` log for a while so nothing is lost silently.
- Endpoints: `POST /api/sync/push` (batch of changes from a device) and `GET /api/sync/pull?since=rev`.
  Bearer token per device, stored hashed; listed and revocable on a Devices page.
- Pairing: on the web, "Connect phone" shows a QR and a short code (valid 10 min). The phone scans or types
  it, and gets its device token. No password or Google sign-in on the phone.
- Upload of a backup file stays, as a way to seed or reset.

### Phone
- One Room migration adds two tables and SQLite triggers, so the ~30 entity classes don't change (smaller
  diff against upstream, and no new backup fields):
  - `sync_ids(table, local_id, sync_id)` — the shared id for each row;
  - `sync_outbox(table, local_id, op, changed_at)` — filled by `AFTER INSERT/UPDATE/DELETE` triggers.
- A WorkManager job pushes the outbox and pulls server changes: after local changes (debounced), on app
  open, and every few hours. Pulled changes are written with the triggers muted (a flag row the triggers
  check), so they don't bounce back.
- Settings → Sync: pair, status (last sync, pending changes), sync now, unpair. Cashiro look.
- Excluded from sync: chat messages, bank notification log, and local-only settings.
- Triggers must be valid on SQLite 3.18 (minSdk 26), and the migration gets the `Api26_Migration` check.

### Web edits that flow back (first set)
- Transaction: category, note, exclude from analytics, delete/restore.
- Add a manual transaction.
- Categories: add, rename.
More (budgets, accounts) later, once the round trip has proven itself.

### Sign-in and accounts
- better-auth Google provider (needs an OAuth client for `pennywise-vm.duckdns.org` from Google Cloud —
  the user creates it; the id and secret go in the VM's `.env`).
- Email + password stays. First account is still created with `SETUP_TOKEN` and becomes the admin.
- Admin page: create/revoke invite links, list users, delete a user (cascades all their data).

## Phases

1. **Multi-user web**: `user_id` everywhere, invite links, Google sign-in, admin page. Shippable alone.
2. **Sync server**: sync ids, revs, tombstones, push/pull, device pairing and tokens, tests.
3. **Phone sync client**: migration + triggers, sync worker, Settings → Sync, Api26 migration check.
4. **Web edits**: the first set above, round-tripped to the phone.
5. **Deploy and check**: VM deploy after 15:30 IST; pair the Pixel, check figures both ways.

## Phase 2 done (2026-12-09)

Branch `feature/web-sync` (not pushed). The server side of sync is built and tested (281 tests):
`sync_rows` with one global rev and tombstones, last write wins per row with a 30-day conflict log, device
pairing with an 8-character code or QR on Settings → Phones, hashed bearer tokens with Unpair, push / pull /
status, and the pages following synced data exactly as an import would. A backup import seeds the sync rows
with stable ids (so a phone paired later meets them) and is refused while a phone is paired. Phase 3 builds
the Android client from `pennywise-web-app/docs/sync-protocol.md`; `src/server/sync/fake-phone.ts` is a
working reference client.

Changes to the design above: the phone's figure settings sync as one `preferences` row (only the settings the
site reads); an imported backup now stores the synced tables' whole rows too (SMS text included), as the
"readable, everything included" decision implies.

## Phase 3 done (2026-12-09)

Branch `feature/web-sync-phone` (not pushed). The Android client is built to `sync-protocol.md`:
- **Schema 76** (`forkSync`): `sync_ids`, `sync_outbox` and `sync_state` plus outbox triggers on all 30 synced
  tables. A mute flag stops the triggers while pulled rows or a restore are written. None of it is in backups.
- **Engine** (`data/sync`):
  - pushes the coalesced outbox, then pulls from the cursor;
  - after pairing, a restore or `cursor_ahead`, a full sync matches rows by local key and gives the rest seed ids;
  - a web row with no id gets a local id and goes back up with it;
  - batch ids are a hash of their content, so retries are idempotent;
  - on 401 it stops and asks to pair again.
- **Scheduling** (`worker/WebSyncScheduler`): 30 s after local changes, on app open, every 6 h, and Sync now.
- **Settings → Backup & import → Sync with web app**: typed address and code (no QR scanner yet), status,
  Sync now, Unpair. The phone's Unpair calls the new `POST /api/sync/unpair`.

Checked on the `Api26_Migration` AVD (SQLite 3.18): a seeded 75 install upgrades to 76 with every row
kept. End to end against a local dev server, on made-up data:
- the first sync matched the phone's figures on the site;
- a category changed on the phone reached the site;
- a change pushed from the server side reached the phone without bouncing back.

## Phase 4 done (2026-12-09)

Branch `feature/web-edits` (not pushed). Edits made on the site go to the phone as sync changes
(`pennywise-web-app/docs/sync-protocol.md`, "Edits made on the site"):
- **One write path** (`server/sync/web.ts`): under the user's sync lock, rows changed the way the phone's own
  code changes them, checked with the push's row checks, written with `deviceId: null` and the server's
  time, then projected, so every page shows them at once. Works with or without a phone paired.
- **Transactions:** category, note and "exclude from analytics"; move to trash and restore (the phone's soft
  delete: the tombstone keeps the row, so the site's Trash can list and restore it); add a manual
  transaction. A row added on the site has no id: pages show it under a negative id taken from its sync id
  until the phone numbers it, and the phone's id replaces it without a copy.
- **Categories:** add; change name, colour or kind. A rename rewrites every row naming the old name, each
  as its own change.
- **Conflicts** (Settings → Phones, while there are any): the last 30 days, field by field, with "Use this
  version" and "Dismiss".
- **Phone:** a full sync now writes site edits made before pairing instead of only matching them.
- **Balances (4b):** adding, trashing and restoring a transaction on the site move account balances
  as the phone does (`server/sync/balances.ts`, a port of `AccountBalanceRepository`). The balance
  rows go up in the same batch as the transaction, so the phone only applies them and never shifts a
  pulled change itself (protocol doc, "Balance rows"). No phone code changed; `SyncWebBalancesTest`
  checks that a pulled web add or trash lands where the phone's own action would.

Checked with server tests for each edit (rows as the phone writes them, auth and isolation), phone JVM
tests pulling each shape the site writes, and a look check on a dev server with made-up data at 390 px
dark and 1440 px light.

- Google OAuth client (phase 1).
- Permission to start the `Api26_Migration` emulator for the migration check (phase 3).
- Pairing on the phone happens on the user's Pixel (phase 5): I can do it only if phone driving beyond
  view-only is allowed for that step.

## Stage 3: split in web sync (2026-12-11)

Branch `feature/web-split` (from `feature/split-77`, not pushed):
- **Phone:** the four split tables (`people_groups`, `people_group_members`, `people_group_bills`,
  `borrowed_bills`) sync like the rest; their triggers come from `forkSync` in the 76→77 step (35 tables,
  140 triggers). `SCHEMA_VERSION` stays 77.
- **Server:** allow-list, keys and import seeding for them. Settle up from the site writes the loan rows the
  phone's `LoanDao.settleLoans` writes (`SyncWebSettleTest` checks the phone lands where its own settle would).
- **Site:** People, a person's page with Settle up, Split groups and a group's page; a transaction links to its split.
- **Later (2026-12-17):** Settle one loan from a person's page (`settleLoan`, the rows `LoanRepository.settleLoan`
  writes, refused when settled or changed since the page loaded); a group's bill shows what is still open of it
  from its loans' remaining amounts (`openOfShare`: exact when the loan holds only that bill, otherwise the share
  capped at what the loan has left, since repayments are kept per loan); "Reimbursable" / "Reimbursed" on
  transactions from `reimbursementStatus` (migration 0008, filled from the synced rows).
- **Totals:** money back counts net (`refundedTotal` / `refundLinkedTotal`, migration 0004); split shares were
  already left out. Golden fixtures regenerated from the app (`WebGoldenExportTest` now lives on this branch).

## Sign in on the phone, and the installable site (2026-12-11)

Branch `feature/sign-in-sync` (not pushed). The owner's decision changed "the phone never signs in
itself": the phone now signs in to the site with **email and password or Google**, and syncs on its own
from then on; the pairing code stays as the fallback (and the F-Droid build has no Google code).
- **Server:** `GET /api/sync/config`, `POST /api/sync/sign-in`, `POST /api/sync/sign-in/google` answer
  the same device token as pairing (same 10-phone limit, per-address rate limit, plus a per-email
  lockout after 5 wrong passwords). Google ID tokens are checked on the server against Google's keys;
  users are found as the site's Google sign-in finds them, and no account is ever made (invite-only
  stays). Devices record how they signed in (migration 0005), shown on Settings → Phones.
- **Phone:** Settings → Sync with web app asks for the address, reads the config, then offers Sign in
  with Google (Credential Manager, `serverClientId` = the site's web client id), email and password,
  or a code. Signed-in phones show the account and Sign out (= unpair). No schema change.
- **Site:** installable (manifest, iOS tags, a service worker that caches the app shell only, an
  offline page). Setup the owner does in Google Cloud: `pennywise-web-app/README.md`, "Google sign-in
  setup".

## One phone per account (2026-12-17, brief 3)

An account syncs with one phone at a time (`pennywise-web-app/docs/sync-protocol.md`, "One phone").
The website keeps a key per install (`phone_key`, migration 0007) and records why and by whom a
phone was signed out. The phone sends its key, asks before taking over, backs up its own
transactions before they are replaced, and replaces its synced tables in one transaction, never
sending what it wiped. A phone another one replaced keeps its data and says where the account
went, with "Use this phone instead". No Room schema change (still 77). Tests: website
`one-phone.test.ts`, phone `OnePhoneSyncTest`, and `LiveSiteSyncTest` 5 and 5b against a local
build.

Review follow-ups (brief 4): the first phone of an account no phone has pushed to (an import, the
website) merges; a phone with accounts, loans, people, its trash and so on but no transactions is
backed up and asked too (`phoneHasData`); what changes on the phone after the backup is saved again
before the replace (a fingerprint of the synced rows, checked before and inside the transaction);
the account's settings and the step after the replace (widgets, SMS rescan) are stored marks kept
with the commit; more than 5% of rows that can't be written stops the replace; a restore waits
while a replace is pending.
