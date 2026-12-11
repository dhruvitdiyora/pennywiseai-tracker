# Sync protocol (server side, v1)

How a paired phone keeps its data and the site's in step. Phase 3 (the Android client) is built from
this page; the server code is in `src/server/sync/`, and `src/server/sync/fake-phone.ts` is a working
client used by the tests.

All bodies are JSON (UTF-8). All times are milliseconds since 1970-01-01 UTC unless a field says
otherwise. Every answer has `Cache-Control: no-store`.

## Contents

1. [Model](#model)
2. [Pairing](#pairing)
3. [Auth](#auth)
4. [Push](#push)
5. [Pull](#pull)
6. [Status](#status)
7. [Unpair](#unpair)
8. [Conflicts](#conflicts)
9. [Tables](#tables)
10. [Ids](#ids)
11. [Edits made on the site](#edits-made-on-the-site)
12. [Limits](#limits)
13. [Errors](#errors)
14. [Worked example](#worked-example)

## Model

- A **row** is one row of one phone table, in the exact JSON shape the phone's backup writes it
  (`BackupModels.kt`: the entity's Kotlin property names, e.g. `merchantName`, `dateTime`), **including
  the phone's local `id`**.
- Each row has a **sync id**: a UUID, the same on every device and on the server. The server keys rows by
  `(user, table, syncId)`. Sync ids are lower case; the server lower-cases what it receives.
- Every write on the server takes the next value of one server-wide counter, the **rev** (an integer,
  starting at 1, only growing). A device pulls "everything after rev N".
- A delete is kept as a **tombstone** (a row with `op: "delete"`), so it reaches every device and a late,
  older upsert can't bring the row back. A transaction's tombstone keeps its last version, marked as the
  phone's trash marks it (`isDeleted: true`, `transactionHash` prefixed `DELETED_<id>_`), so the site can
  list it in Trash and put it back; other tables' tombstones hold no data.
- Within one user, revs are committed in order: a pull never skips a rev that commits later. (Every write
  to a user's rows, pushes and imports alike, takes that user's lock.) Revs of different users interleave;
  a device only ever sees its own user's.

## Pairing

1. A signed-in user opens **Settings → Phones** on the site and taps **Pair a phone**. The site shows:
   - a code: 8 characters from `23456789ABCDEFGHJKMNPQRSTVWXYZ` (no 0/O, 1/I/L, U), shown as `ABCD-EFGH`;
   - the site's address (`url`, e.g. `https://pennywise.example.test`, no trailing slash);
   - a QR code whose text is the JSON `{"url":"<site address>","code":"<8 characters>"}`.

   A code works **once**, for **10 minutes**. A user has at most 3 working codes; making a fourth stops
   the oldest. Only a hash of the code is stored.
2. The phone sends:

   ```http
   POST <url>/api/sync/pair
   Content-Type: application/json

   {"code": "ABCD-EFGH", "deviceName": "Pixel 8"}
   ```

   - `code`: case and spaces/dashes don't matter.
   - `deviceName`: shown on the site; trimmed, at most 60 characters; empty or missing means `"Phone"`.
   - No session or token. Body at most 4 KB.
3. Answer `200`:

   ```json
   {"deviceId": "4f1d…-…", "token": "pws_<43 characters>"}
   ```

   The phone keeps both (the token in encrypted storage). The token is never shown again; only its
   sha256 is stored. `deviceId` is a UUID.

Failures: a wrong, used or expired code all answer the same `400 code_invalid`. Too many tries from one
address: `429 rate_limited` with `Retry-After` (seconds). An account with 10 paired phones:
`409 too_many_devices` (that code is then used up). See [Errors](#errors).

**Unpairing** happens on the site (Settings → Phones → Unpair) or on the phone ([Unpair](#unpair)).
From then on the token gets `401` on every call. A phone that gets `401` should stop syncing and show "pair again"; pairing again makes a new
device with a new `deviceId`.

## Auth

Every `/api/sync/*` call except `pair` needs:

```http
Authorization: Bearer pws_<43 characters>
```

A missing, malformed, unknown or revoked token answers `401 unauthorized` (with `WWW-Authenticate:
Bearer`). A token only ever reads and writes its own user's rows.

## Push

```http
POST /api/sync/push
Authorization: Bearer pws_…
Content-Type: application/json

{
  "batchId": "8b6f0a8e-2a8e-4b8f-9d61-6c3f0b8e1a20",
  "clientTime": "2026-12-09T14:05:00",
  "appVersion": "2.28.0",
  "databaseVersion": 76,
  "changes": [
    {"tbl": "transactions", "syncId": "…", "op": "upsert", "changedAt": 1796831100000, "data": { … }},
    {"tbl": "transactions", "syncId": "…", "op": "delete", "changedAt": 1796831100000}
  ]
}
```

| Field | Required | Meaning |
|---|---|---|
| `batchId` | yes | 1–100 characters from `A–Z a–z 0–9 . _ : -`. Use a new UUID per batch; **reuse it only to retry that same batch**. |
| `changes` | yes | At most 1000. Applied in order. |
| `clientTime` | no | The phone's local date-time (`yyyy-MM-ddTHH:mm[:ss[.ffffff]]`, no zone). The site's figures are "as of" this day, as with a backup's `_created`. Send it on every push. |
| `appVersion` | no | Shown on the site's Import page. At most 60 characters kept. |
| `databaseVersion` | no | The phone's Room version (an integer). Informational. |

Each change:

| Field | Required | Meaning |
|---|---|---|
| `tbl` | yes | A table from the [allow-list](#tables). |
| `syncId` | yes | The row's UUID (any version; any case). |
| `op` | yes | `"upsert"` or `"delete"`. |
| `changedAt` | yes | When the change was made on the phone (ms, an integer, 0 … 8.64e15). A value ahead of the server's clock is treated as the server's now, so a fast clock can't win every later change. |
| `data` | for `upsert` | The whole row, a JSON object, as the backup writes it, local `id` included. Ignored for `delete`. |

Answer `200`:

```json
{"rev": 1842, "results": [{"syncId": "…", "status": "applied"}, {"syncId": "…", "status": "stale"},
 {"syncId": "x", "status": "rejected", "reason": "bad_sync_id"}]}
```

- `results` has one entry per change, in order. `syncId` is the lower-cased id for a valid change, or the
  value as sent for a rejected one.
- `status`:
  - `applied`: the change is now the row's version (or was already: same content, see below).
  - `stale`: the server holds a newer version ([conflict rule](#conflicts)); the change was logged as a
    conflict and not applied. The phone should pull to get the winner.
  - `rejected`: the change was bad; `reason` says why. Nothing was stored for it. Other changes in the
    batch are unaffected. Reasons: `unknown_table`, `bad_sync_id`, `bad_op`, `bad_changed_at`,
    `missing_data`, `too_large` (row over 64 KB as JSON), `invalid_row` (not an object, nested deeper
    than 16, or — for a table the site shows — doesn't pass the import's row check, e.g. a transaction
    without `amount` or with an unknown `transactionType`).
- `rev`: the user's latest rev after this batch.
- **Idempotent:** a batch whose `(device, batchId)` was seen before (answers are kept at least 7 days) gets
  the first answer again, and nothing is written, even if the body differs. Once forgotten it is applied afresh, which is
  harmless: unchanged content makes no new rev.
- **Same content:** an upsert whose data equals what the server holds (same keys and values, key order
  ignored), or a delete of a row already deleted, takes no new rev. The row is marked as this device's
  change at this `changedAt`, so other devices have nothing new to pull. This is what makes a phone's
  first sync after an import cheap.
- Several changes to one `syncId` in one batch are applied in order, each against the result of the last.
- Stored text has NUL characters removed and broken surrogate pairs replaced by U+FFFD (Postgres can't
  hold them), in values and keys. Everything else is stored as sent.
- A whole batch is one database transaction: if the server fails mid-way, nothing of it is kept and the
  phone retries with the same `batchId`.

Batches bigger than the limits are refused whole: `413 too_many_changes` (over 1000 changes) or
`413 too_large` (body over 8 MiB). A first sync of a large phone goes in several batches.

## Pull

```http
GET /api/sync/pull?since=1700&limit=500
Authorization: Bearer pws_…
```

| Parameter | Default | Meaning |
|---|---|---|
| `since` | `0` | The cursor: the phone has everything up to this rev. A whole number. |
| `limit` | `500` | Rows per page: a whole number of up to 6 digits, held to 1–1000. |
| `includeOwn` | off | `1` or `true`: include this device's own changes too. |

Answer `200`:

```json
{
  "changes": [
    {"tbl": "transactions", "syncId": "…", "op": "upsert", "changedAt": 1796831100000, "data": { … }, "rev": 1701, "deviceId": "…"},
    {"tbl": "transactions", "syncId": "…", "op": "delete", "changedAt": 1796831200000, "rev": 1705, "deviceId": null}
  ],
  "nextSince": 1705,
  "hasMore": false
}
```

- Changes come in rev order, each row once, at its latest version (a row edited three times since
  `since` comes once).
- `deviceId` is the device that made the change; `null` for a row from a backup import or an edit made on
  the site ([Edits made on the site](#edits-made-on-the-site)).
- A `delete` of a transaction carries `data`: the trashed row its tombstone keeps (see [Model](#model)).
  Other deletes have none. A phone applying a delete can ignore it.
- **Own changes are left out** by default: the phone already has them. `nextSince` still moves past them.
  Use `includeOwn=1` with `since=0` to rebuild a phone from the server (e.g. after a reinstall that kept
  the token).
- A page stops early once it holds 8 MiB of row data (always at least one row).
- `hasMore: true` → pull again at once with `since = nextSince`. `hasMore: false` → `nextSince` is the
  user's latest rev; store it and use it next time.
- Store the cursor **after** writing the page's rows. The next pull's `since` tells the server what the
  phone has; the server uses it to tell conflicts (below).
- `since` beyond the user's latest rev (the server was restored from an older backup) answers
  `409 cursor_ahead`: pull again from `since=0`.
- Applying a pulled change on the phone: `upsert` → insert or replace the row with this `syncId` (map the
  row's local `id` as described under [Ids](#ids)); `delete` → delete it if present. Write pulled rows
  without recording them as local changes, so they aren't pushed back.

## Status

```http
GET /api/sync/status
Authorization: Bearer pws_…
```

```json
{
  "rev": 1842,
  "device": {"id": "…", "name": "Pixel 8", "pairedAt": "2026-12-09T08:37:12.000Z", "lastSeenAt": "2026-12-09T14:05:01.000Z",
             "lastPushRev": 1842, "lastPullRev": 1705},
  "tables": {"transactions": {"live": 20412, "deleted": 37}, "preferences": {"live": 1, "deleted": 0}},
  "conflicts": 2
}
```

- `rev`: the user's latest rev. `lastPushRev`: the user's rev after this device's last push.
  `lastPullRev`: the highest `since` this device has pulled from. `lastSeenAt`: the last authenticated
  call (updated at most once a minute).
- `tables`: rows on the server per table, for the phone's Sync screen. Tables with no rows are missing.
- `conflicts`: losing versions kept on the server (last 30 days).

## Unpair

```http
POST /api/sync/unpair
Authorization: Bearer pws_…
```

The phone unpairs itself (its own Settings → Sync → Unpair): answer `200 {"ok": true}`, and the token
gets `401` from then on, exactly as an unpair on the site. No body. A phone should forget its token
whatever the answer; the site's Settings → Phones still lists the phone if the call never arrived.

## Conflicts

**Last write wins, per row.** A change wins over the version the server holds when its `changedAt` is
later; on a tie, the one with the larger device id wins (device ids compared as lower-case strings; the
import's and the web's `null` counts as the empty string, the smallest). The same device's own later
write always replaces its earlier one on a tie.

The version that loses is kept in `sync_conflicts` for 30 days (table, sync id, data, `changedAt`, device,
when it lost), so nothing is lost silently:

- a `stale` change (it lost on arrival) is logged;
- a winning change that overwrites a **different device's** version that this device hadn't pulled yet
  (its rev is above the device's last `since`) logs that overwritten version — unless the two hold the
  same content, or the overwritten version is an import's seed row.

There is no merge of fields: the whole row wins or loses. The site lists the log on **Settings → Phones →
Conflicts**, where a losing version can be used (it is written again as an edit made on the site) or
dismissed. An edit made on the site never logs the version it replaces: it was made from that version.

## Tables

Synced (`src/server/sync/tables.ts`, `SYNC_TABLES`; the backup's `database` keys):

`transactions`, `categories`, `cards`, `account_balances`, `subscriptions`, `merchant_mappings`,
`merchant_aliases`, `unrecognized_sms`, `rules`, `rule_applications`, `exchange_rates`, `budgets`,
`budget_categories`, `transaction_splits`, `loans`, `transaction_groups`, `trip_exclusions`, `profiles`,
`people`, `budget_month_snapshots`, `budget_category_month_snapshots`, `tags`,
`transaction_tag_cross_refs`, `recurring_transactions`, `goals`, `goal_contributions`, `loan_shares`,
`card_spend_goals`, `reward_hints`, `loan_events`, `refund_links`, `people_groups`, `people_group_members`,
`people_group_bills`, `borrowed_bills`, and `preferences` (below).

Not synced (a change to these is `rejected: unknown_table`):

| What | Why |
|---|---|
| `chat_messages` | The on-device AI chat stays on the phone, like the model that wrote it. |
| `bank_notifications` | A log of the bank-app notifications that phone saw; it only means something there. |
| `webhook_*` tables | Each phone sends its own webhooks, and they hold secrets. They aren't in backups either. |
| other `preferences` | Theme, SMS scan state, developer options, language and the like are device-local. |
| receipts | Photos and PDFs are files, not rows, and can be tens of MB. |

A new phone table must be added to the allow-list on the server before phones send it.

**Tables the site shows** (`transactions`, `transaction_splits`, `transaction_groups`, `categories`,
`tags`, `transaction_tag_cross_refs`, `account_balances`, `cards`, `profiles`, `merchant_aliases`,
`exchange_rates`, `loans`, `loan_shares`): an upsert must pass the same row check as a backup import
(`ROW_TYPES` in `src/server/import/parse.ts`; same defaults for missing fields). After each push the site's
pages are brought up to date from the stored rows and show them exactly as an import of the same rows would.
Splits, tag links and loan shares show only while the transaction (and tag, loan) they point at exists, as
in an import. The other tables are stored only, for phones.

`refund_links` (money back, upstream #1745) is stored only. A transaction's `refundedTotal` and
`refundLinkedTotal` (each side's sum of its live links, kept in step by the phone) arrive with the transaction
row and are kept as sent, and the site's figures use them as the phone's `countedAmount()` does: a linked
purchase counts net of its money back in its own month, and the linked part of the incoming row isn't income.
The site doesn't re-derive them from the links.

**Split groups** (phone schema 77): `people_groups` (a saved list of people, with a `uid`), `people_group_members`
(group, person), `people_group_bills` (the group a split bill belongs to) and `borrowed_bills` (a bill somebody else
paid: the expense is your part, `amount` of it is owed on the BORROWED loan `loanId`, `billTotal` is the whole bill).
They are stored only, like `people` and `loan_events`; the site's People and Groups pages read them, with `people`,
`loans` and `loan_shares`, straight from the stored rows. A split bill's shares are `loan_shares` rows and its
`lentSharesTotal`, which the site's figures already take off (only your part counts).

**`preferences`** is one row with the fixed sync id `seedSyncId("preferences", "settings")`
= `9b870277-b289-5ddb-996f-505968dd296c` (see [Ids](#ids)). Its data has the backup's `preferences` shape, and the server keeps only:

```json
{"settings": {"booleans": {"count_credit_as_expense": false, "count_lent_borrowed_in_net_worth": false,
  "unified_currency_mode": false, "dark_theme_enabled": true},
  "ints": {"budget_cycle_start_day": 1}, "longs": {"selected_profile_id": 1},
  "strings": {"base_currency": "INR", "display_currency": "INR"}},
 "app": {"ignored_accounts": []}}
```

Other keys are dropped before storing; a key of the wrong type is dropped. These settings set how the
site's figures are worked out (as in a backup).

## Ids

**Local ids.** Rows reference each other by the phone's local ids (`transactionId`, `loanId`,
`categoryId`, `groupId`, `profileId`, …), as in a backup. The server stores and passes them on unchanged and
never renumbers them. So:

- **One phone is the id authority** for a user. Its local ids are the ids in every row.
- A second phone that applies pulled rows must keep the rows' `id` values (or map them consistently and map
  every reference the same way). The simplest client keeps the pulled `id`.
- Rows made on the site (a new transaction, category or [balance row](#balance-rows)) carry **no** local `id`. The id-authority phone
  gives each one an id when it pulls it and pushes the row back with that id, under the same sync id; until
  then the row's references can only point at existing rows. The site shows such a row under
  `-(first 48 bits of its sync id)` (always negative, so never a phone id) and moves it to the phone's id
  when that arrives, so it is never listed twice.

**Sync ids for existing rows.** When sync is first set up on a phone, rows that already exist get the sync
id

```
uuidV5(namespace = 3b0f6d0e-6b5a-4f43-9c1e-6e2f5d7a8c41, name = "<table>:<local key>")
```

(RFC 9562 UUID version 5: SHA-1 of the namespace's 16 bytes then the name's UTF-8, version 5, variant
10). The local key is the decimal `id`, except:

| Table | Local key |
|---|---|
| `merchant_mappings`, `merchant_aliases` | `merchantName` |
| `transaction_tag_cross_refs` | `transactionId:tagId`, e.g. `12:3` |
| `trip_exclusions` | `groupId:transactionHash` |
| `people_group_members` | `groupId:personId`, e.g. `4:9` |
| `people_group_bills`, `borrowed_bills` | `transactionId` |
| `rules`, `rule_applications` | their text `id` |
| `preferences` | `settings` |

Example: transaction `id` 1 → `uuidV5(ns, "transactions:1")`. Rows made after that get a random UUID (v4).
`src/server/sync/tables.ts` (`seedSyncId`) is the reference, with a test against the RFC's own example.

**Seeding from an import.** A backup file imported on the site (only possible while no phone is paired)
replaces that user's synced rows with the file's rows, each under the id above, with `changedAt: 0` and
`deviceId: null`. So when a phone pairs later, its first sync lands on the same rows instead of making
copies, and any change from the phone wins.

**A phone's first sync** (recommended order):

1. Pair; set the cursor to 0.
2. Give existing rows their sync ids as above.
3. Push every row in batches (`changedAt` = now), then pull from 0. Rows equal to what an import seeded
   cost no new rev.
4. Rows pulled in step 3 that the phone doesn't have came from an older import (or another phone). If this
   phone should be the truth, push a `delete` for each (with `changedAt` = now); otherwise insert them.

## Edits made on the site

A signed-in user can change some data on the site itself (routes under `/api/edits/`, signed in and with
the `x-pennywise: 1` header). Each edit, under the user's lock, reads the rows it changes from the stored
rows, changes them the way the phone's own code would, checks them with the same row checks as a push, and
writes them as a push does, with `deviceId: null` and `changedAt` = the server's time (moved past the held
row's if that one is later). A paired phone gets them on its next pull; with no phone paired they wait for
the next pairing's full sync. There the phone writes a site change (`deviceId` null, `changedAt` after 0)
over its own row with the same key, and moves the row to its trash for a site delete, unless its own row
changed later (its `updatedAt`); rows from an import (`changedAt` 0) are only matched, as before. Rows from an import made before sync existed aren't in the stored rows; the
site can't edit those until the backup is imported again or a phone has synced.

| Edit | What is written (as the phone does) |
|---|---|
| Transaction category, note, "exclude from analytics" | The transaction with only those fields and `updatedAt` changed (`updateCategoryById`, `updateTransaction`, `setExcludedFromAnalytics`) |
| Move to trash | A `delete` whose tombstone keeps the row with `isDeleted: true`, the hash prefixed `DELETED_<id>_` and `updatedAt` (`softDeleteTransaction`); the phone applies it as a move to its trash. Plus its [balance rows](#balance-rows) (`deleteWithBalanceShift`) |
| Restore | An `upsert` of that row with `isDeleted: false`, its hash kept (`undoDeleteTransaction`). Plus its [balance rows](#balance-rows) (`restoreWithBalanceShift`) |
| Add a transaction | A manual entry with no `id`: `bankName` "Manual Entry" unless an account is picked, `transactionHash` = MD5 of `MANUAL_<amount>_<merchant>_<date-time as LocalDateTime.toString()>` (`AddTransactionUseCase`), refused if that hash exists. With an account picked, plus its [balance rows](#balance-rows) (`insertTransactionWithBalance`) |
| Add a category | No `id`, not built in, `displayOrder` 999 (`createCategory`) |
| Edit a category | Name, colour, kind (a built-in keeps its kind and gets `systemName` pinned). A new name also rewrites, each as its own change, every row naming the old one (`renameReferences`, `RuleRepository.renameCategory`): transactions' `category` and `budgetCategory` (with `updatedAt`), splits, budget allocations (merged into one already named the new name in the same budget), budget month snapshots, merchant mappings, recurring entries, subscriptions and rules. Trashed transactions are renamed in their tombstones, with no new rev |
| Settle up with a person (People → a person → Settle up) | Each of their open loans (`personId`, or the loans' `personName` when they have none) with `status: "SETTLED"`, `remainingAmount: "0"`, `settledAt` and `updatedAt` now, nothing else changed (`LoansViewModel.settleUp` → `LoanDao.settleLoans`). No repayment, balance row or loan event, as on the phone; split shares and bills others paid stay. What was still owed to you is forgiven and counts as spent in the cycle it was settled in, as on the phone (#938) |
| Use a conflict's version | That version, as an edit made now |

Times the site writes (`updatedAt`, `createdAt`) are the browser's local time, as the phone writes its own.

### Balance rows

Adding, trashing and restoring a transaction move account balances on the site exactly as the same action
does on the phone (`AccountBalanceRepository`; the site's port is `src/server/sync/balances.ts`). The
`account_balances` rows it writes go in the **same batch** as the transaction, so a phone applies them as
they are and never shifts a balance for a pulled change itself. A phone's own actions already push their
balance rows, so nothing is ever shifted twice.

- **SMS-tracked accounts, cards and loans:** a new row, a copy of the account's latest row with `balance`
  moved by the signed effect (`signedBalanceEffect`, which flips for cards and loans; `transferLegEffect` for a
  standalone transfer's legs; a paired leg moves only its own account), `sourceType: "TRANSACTION"`,
  `smsSource: null`, and `transactionId` = the transaction's phone id (null for a delete, and for a row
  added on the site, which has no id yet).
- **Manual accounts** (an `OPENING` row, or a legacy latest `MANUAL` row with no SMS history, not a card or
  loan): if there is no `OPENING` row yet, one is written first from the rows *before* the change
  (latest balance − the signed sum of its live transactions in its currency, just before the account's
  first row). Then its newest `MANUAL` row is updated to opening + the signed sum after the change.
- **No balance row, no account:** nothing is written.
- New rows have no `id` (like other rows made on the site): the phone numbers them and pushes them back.
- A row stamped "now" uses the browser's local time, moved past the account's newest row if that is later
  (the newest row is the balance, and the phone keeps one row per account and time).
- A transaction in another currency than its account's moves nothing, on the site as on the phone
  (`movesIn`): the amount isn't converted, and money in different currencies is never summed.
- Category, note and "exclude from analytics" edits move no balance, as on the phone. Neither does "Use
  this version" on a conflict: it writes the version as it was.

## Limits

| What | Limit | When over |
|---|---|---|
| Changes per push | 1000 | `413 too_many_changes` |
| Push body | 8 MiB | `413 too_large` |
| One row (as JSON) | 64 KiB, nesting depth 16 | `rejected: too_large` / `invalid_row` |
| Pull page | `limit` ≤ 1000 rows (default 500), and 8 MiB of row data | page ends early, `hasMore: true` |
| Pairing body | 4 KiB | `400 bad_request` |
| Pairing tries | 10 per 15 minutes per address (the last `X-Forwarded-For` entry, as the site's proxy sets it) | `429 rate_limited` |
| Working pairing codes | 3 per user, 10 minutes each, one use | the oldest stops working |
| Paired phones | 10 per user | `409 too_many_devices` |
| Conflict log | 30 days | deleted |
| Batch answers kept (idempotency) | at least 7 days | a retry is applied afresh |

## Errors

Phone-facing errors are `{"error": "<code>", "message": "<text a person can read>"}`. Codes are stable;
messages may change.

| Status | `error` | When |
|---|---|---|
| 400 | `bad_request` | Body isn't UTF-8 JSON, isn't an object, or `changes` isn't a list |
| 400 | `bad_batch_id` | `batchId` missing or not 1–100 of `A–Z a–z 0–9 . _ : -` |
| 400 | `bad_since` / `bad_limit` | Pull parameters aren't whole numbers |
| 400 | `code_invalid` | Pairing code wrong, used or expired (one answer for all three) |
| 401 | `unauthorized` | No token, a wrong one, or the phone was unpaired |
| 409 | `too_many_devices` | 10 phones already paired |
| 409 | `cursor_ahead` | `since` is past the user's latest rev: pull from 0 |
| 413 | `too_many_changes` / `too_large` | Over the push limits |
| 429 | `rate_limited` | Too many pairing tries; see `Retry-After` |
| 500 | — | Server error; nothing from that call was kept. Retry later (same `batchId` for a push). |

The site's own routes (signed in, with the `x-pennywise: 1` header): `POST /api/sync/codes` → `{code,
expiresAt, url}`; `DELETE /api/sync/devices/<deviceId>` → `{ok: true}` or `404`. They answer
`{"error": "<text>"}` like the site's other routes. A backup import (`POST`/`DELETE /api/import`) while a
phone is paired answers `409 {"error": "Sync is on; unpair your phone to import a file."}`.

## Worked example

Made-up data. One user; phone P (`deviceId` `aaaa…`) and phone Q (`bbbb…`, so Q wins ties against P).
`ns` is the seed namespace.

**1. First sync.** P pairs with code `K7QM-4XRT` and gets its token. It has one transaction (`id` 1) and
one category (`id` 3), so their sync ids are `t1 = uuidV5(ns, "transactions:1")` and
`c3 = uuidV5(ns, "categories:3")`. It pushes:

```json
{"batchId": "b-001", "clientTime": "2026-12-09T09:00:00", "changes": [
  {"tbl": "categories", "syncId": "<c3>", "op": "upsert", "changedAt": 1796806800000,
   "data": {"id": 3, "name": "Food", "color": "#4caf50"}},
  {"tbl": "transactions", "syncId": "<t1>", "op": "upsert", "changedAt": 1796806800000,
   "data": {"id": 1, "amount": "12.50", "currency": "EUR", "merchantName": "Example Cafe", "category": "Food",
            "transactionType": "EXPENSE", "dateTime": "2026-12-08T13:10:00", "transactionHash": "h1"}}
]}
```

Answer: `{"rev": 2, "results": [{"syncId": "<c3>", "status": "applied"}, {"syncId": "<t1>", "status": "applied"}]}`.
The site's Transactions page now shows Example Cafe, 12.50 EUR. P pulls `since=0`:
`{"changes": [], "nextSince": 2, "hasMore": false}` (its own rows aren't sent back). P stores cursor 2.

**2. An edit.** At 10:00 the user changes the amount on P:

```json
{"batchId": "b-002", "changes": [{"tbl": "transactions", "syncId": "<t1>", "op": "upsert", "changedAt": 1796810400000,
  "data": {"id": 1, "amount": "14.00", "currency": "EUR", "merchantName": "Example Cafe", "category": "Food",
           "transactionType": "EXPENSE", "dateTime": "2026-12-08T13:10:00", "transactionHash": "h1"}}]}
```

→ `{"rev": 3, "results": [{"syncId": "<t1>", "status": "applied"}]}`. Q, paired since, pulls `since=0`
and gets `c3` (rev 1) and `t1` at 14.00 (rev 3), `nextSince: 3`.

**3. A delete.** At 11:00 the user deletes the transaction on Q:
`{"batchId": "q-001", "changes": [{"tbl": "transactions", "syncId": "<t1>", "op": "delete", "changedAt": 1796814000000}]}`
→ `{"rev": 4, …"applied"}`. The site's pages drop it. P pulls `since=2`:
`{"changes": [{"tbl": "transactions", "syncId": "<t1>", "op": "delete", "changedAt": 1796814000000, "rev": 4, "deviceId": "bbbb…"}], "nextSince": 4, "hasMore": false}`
and deletes its row.

**4. A conflict.** P was offline and, at 10:30 (before Q's delete), had renamed the category; Q renamed it
at 10:45. Q pushes first:
`{"tbl": "categories", "syncId": "<c3>", "op": "upsert", "changedAt": 1796813100000, "data": {"id": 3, "name": "Eating out", "color": "#4caf50"}}`
→ applied, rev 5. Then P comes online and pushes its older rename:
`{"tbl": "categories", "syncId": "<c3>", "op": "upsert", "changedAt": 1796812200000, "data": {"id": 3, "name": "Meals", "color": "#4caf50"}}`
→ `{"rev": 5, "results": [{"syncId": "<c3>", "status": "stale"}]}`. "Meals" goes to the conflict log
(status shows `"conflicts": 1`), the server keeps "Eating out", and P's next pull (`since=4`) brings it.
Had P's change been later (say 10:50), it would have won, and Q's "Eating out" — written after P's last
pull — would have been the one logged.
