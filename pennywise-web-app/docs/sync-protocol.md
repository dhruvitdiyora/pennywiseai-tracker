# Sync protocol (server side, v1)

How a paired phone keeps its data and the site's in step. Phase 3 (the Android client) is built from
this page; the server code is in `src/server/sync/`, and `src/server/sync/fake-phone.ts` is a working
client used by the tests.

All bodies are JSON (UTF-8). All times are milliseconds since 1970-01-01 UTC unless a field says
otherwise. Every answer has `Cache-Control: no-store`.

## Contents

1. [Model](#model)
2. [Pairing](#pairing)
3. [Sign in](#sign-in)
4. [One phone](#one-phone)
5. [Auth](#auth)
6. [Push](#push)
7. [Pull](#pull)
8. [Status](#status)
9. [Unpair](#unpair)
10. [Conflicts](#conflicts)
11. [Tables](#tables)
12. [Ids](#ids)
13. [Edits made on the site](#edits-made-on-the-site)
14. [Activity](#activity)
15. [Limits](#limits)
16. [Errors](#errors)
17. [Worked example](#worked-example)
18. [Checking against a real site](#checking-against-a-real-site)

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

1. A signed-in user opens **Settings → Phone** on the site and taps **Pair a phone**. The site shows:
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
address: `429 rate_limited` with `Retry-After` (seconds). Another phone signed in: see
[One phone](#one-phone) (the code is not used up by a refusal). See [Errors](#errors).

**Unpairing** happens on the site (Settings → Phone → Unpair) or on the phone ([Unpair](#unpair)).
From then on the token gets `401` on every call. A phone that gets `401` should stop syncing and show "pair again"; pairing again makes a new
device with a new `deviceId`.

## Sign in

Instead of a code, the phone can sign in to the site with the user's **email and password** or their
**Google account**, and gets the same device token pairing gives. From then on it syncs like a paired
phone; [Auth](#auth), [Unpair](#unpair) and [One phone](#one-phone) are the same. Signing in **never makes an
account**: someone without one signs up on the website with an invite first, exactly as for the site.

### Config

```http
GET <url>/api/sync/config
```

No session or token. What the phone shows before anyone signs in:

```json
{"server": "PennyWise", "version": "0.1.0", "protocol": 1,
 "signIn": {"password": true, "google": true, "code": true},
 "google": {"webClientId": "1234-abc.apps.googleusercontent.com"}}
```

- `google` is `null` (and `signIn.google` false) unless the site has Google sign-in set up
  (`GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`).
- `webClientId` is the site's **Web** OAuth client id. It is public (it is in every Google sign-in
  link the site makes). The Android app passes it to Credential Manager as `serverClientId`, so the
  ID token it gets is addressed (`aud`) to the site. No client id is built into the app.

### Email and password

```http
POST <url>/api/sync/sign-in
Content-Type: application/json

{"email": "someone@example.test", "password": "…", "deviceName": "Pixel 8"}
```

- Checked with the site's own password hashing. A wrong password, an unknown email and an account
  with no password (Google only) all answer the same `401 sign_in_failed`, in about the same time.
- **Lockout:** 5 wrong passwords for one email within 15 minutes lock that email (any password, from
  any address) until the oldest of them is 15 minutes old: `429 rate_limited` with `Retry-After`. A
  right password clears the count.
- The password is never stored or logged; only the token's sha256 is kept, as for pairing.

### Google

```http
POST <url>/api/sync/sign-in/google
Content-Type: application/json

{"idToken": "<Google ID token (a JWT)>", "deviceName": "Pixel 8"}
```

The server checks the token itself: RS256 signature against Google's published keys
(`https://www.googleapis.com/oauth2/v3/certs`, cached as long as Google's `Cache-Control` says, and
fetched again for an unknown key id at most once a minute); `iss` is `accounts.google.com` or
`https://accounts.google.com`; `aud` is the site's `GOOGLE_CLIENT_ID`; `exp` not passed (60 s of clock
skew); `email_verified` true. Then it finds the user the way the site's own Google sign-in does:

1. the user this Google account (`sub`) is already linked to; else
2. the user with the token's email, and Google is linked to them (the site links Google to a
   password account with the same confirmed address too); else
3. nobody: `403 needs_invite`. No account is made.

### Answer

Both answer `200`:

```json
{"deviceId": "4f1d…-…", "token": "pws_<43 characters>", "account": {"email": "someone@example.test", "name": "Someone"}}
```

Keep the token as for pairing. The site's Settings → Phone lists the phone with how it signed in
("Signed in with Google", "Signed in with email and password", "Paired with a code"), and Unpair works
the same. Signing out on the phone is [Unpair](#unpair).

Failures: `400 bad_request`; `401 sign_in_failed` (password); `401 google_token_invalid` (signature,
issuer, audience, expiry or a malformed token: one answer); `401 google_email_unverified`;
`403 needs_invite`; `404 google_off` (the site has no Google client); `409 too_many_devices`;
`429 rate_limited` with `Retry-After` (10 tries per 15 minutes per address, password and Google
together, or the email's lockout); `503 google_unavailable` (Google's keys couldn't be fetched; retry).

## One phone

An account syncs with **one phone at a time**. Signing in (or pairing) on a new phone brings the
account's data down to it; the phone signed in before is signed out of sync and keeps its copy.

**The phone key.** The app makes a random `phoneKey` (16–64 of `A–Z a–z 0–9 - _`) once per install and
keeps it out of every backup, so a restored or cloned phone makes a new one. It sends it in the
body of all three sign-in ways (`pair`, `sign-in`, `sign-in/google`), and as the `X-Phone-Key` header
on its other calls. A device an older app made has no key until the first call that carries one.

Sign-in body, besides the fields above:

| Field | Meaning |
|---|---|
| `phoneKey` | This install's key. Without it the phone can't take over (an older app). |
| `takeOver` | `true` once the person agreed: sign the other phone out, and replace this phone's data when that is what happens. |
| `phoneTransactions` | How many transactions the phone holds now (0 or missing: none). |
| `phoneHasData` | `true` when the phone holds things of its own besides transactions: accounts, loans, people, budgets, goals, its own categories, rows in its trash. Anything but `true` counts as no. |
| `phoneSample` | Its oldest transactions (by id, live or in the trash, at most 50) as `[{id, h}]`: `h` is the sha256 (hex) of the transaction hash with its `DELETED_<n>_` and `MERGED_` prefixes taken off. Never the hash itself, an amount or SMS text. Anything not well formed (more than 50, a repeated id, `h` not 64 hex) counts as none. See *First phone and an import* below. |

Checked only after the credentials (password, Google token or code) are right; nothing about the
account is said before. Under the user's sync lock:

- **Another phone signed in** (a working device with another key, or none) and no `takeOver`:
  `409 phone_in_use` with `phone: {name, lastSyncedAt}` (the one seen last), `others` (how many),
  and the facts below. Nothing is signed out and a pairing code isn't used up. A sign-in without
  a `phoneKey` gets `409 too_many_devices` instead, with the same words in `message`: an older app
  explains that code as "remove a phone on the website first".
- **No other phone**, but this phone's data would be replaced (`mode: "replace"`, and
  `phoneTransactions` > 0 or `phoneHasData`, or no `phoneKey` while `foreignImport`) and no
  `takeOver`: `409 replaces_phone_data` with the facts.
- Otherwise `200` with the device token. With `takeOver`, every other working device is revoked
  (`revoked_reason` `replaced`, `revoked_by` the new device) and the activity log gets one line,
  "Pixel 10 took over from Pixel 9" (`kind: "bulk"`, `action: "took_over"`, `info.from`: the names),
  which can't be undone. A working device with the **same** key (this phone, whose token was lost)
  is replaced without asking and without a log line.

The facts, in both 409s and the 200:

| Field | Meaning |
|---|---|
| `lastPhone` | This key was the account's last phone: the latest device that ever pushed has it. (A device that never pushed changed nothing.) |
| `firstPhone` | No device has ever pushed to the account: it was filled by an import or on the website, or not at all. |
| `foreignImport` | `firstPhone`, and the account holds imported rows (no device, `changedAt` 0, outside the defaults) that weren't recognised as this phone's own, while the phone may hold data of its own. |
| `accountEmpty` | The account holds nothing but the app's defaults (`categories`, `profiles`, `preferences`), e.g. a first phone or after Delete my data. |
| `accountTransactions` | Live transactions on the account. |
| `mode` | `merge` when `lastPhone`, `accountEmpty`, or `firstPhone` without `foreignImport`: there is no other phone whose data this one must follow, so the phone's first sync matches and pushes, as before. Otherwise `replace`: the phone saves a backup of its own data, downloads the whole account (`includeOwn=1` from 0), replaces its synced tables with it in one transaction without sending anything of what it wiped, and only then syncs as usual. |
| `replaced` | (200 only) the names of the phones it signed out. |

**First phone and an import.** A first sync's merge binds rows by their local id, so an account
filled by a backup of a *different* phone would overwrite (and, by the seed rule, trash) this
phone's rows that happen to share ids. So a first phone merges with an import only when:

- the phone holds nothing (`phoneKey` sent, `phoneTransactions` 0, no `phoneHasData`): it simply gets the account's data;
- or the import is this phone's own backup, told by content: of the `phoneSample` ids the import
  also holds, at least 80% carry the same `h`, and at least min(3, sample size) do.

Otherwise `mode` is `replace` and the phone is asked (`replaces_phone_data`, saving its backup first).
An account filled only on the website (no `changedAt` 0 rows) merges as before. An app that sends
no sample gets `replace` with the question, never a silent overwrite; one that sends no key either is asked too.

Why this sample and threshold: ids are never reused on a phone, so its oldest rows that still exist
were there when any earlier backup was made; a deleted row is still sampled (from the trash) with the
`DELETED_` prefix taken off; an edit keeps the hash; a row deleted for good is simply not sampled.
A hash is built from the SMS or from what was typed (amount, merchant, time), so another phone's row
with the same id almost never matches, while a few rows from the same SMS on both phones stay under
80%. The 20% slack covers rows a restore or merge gave a new hash in between; the floor of 3 keeps one
shared row from deciding. With no other phone named, the phone's sheet says why it takes the account's data:
an import of another phone's backup (`foreignImport`), or a phone that synced last but is signed out now.

A site from before this section answers none of these fields: the phone merges, as before.

**A replaced phone** gets `401 replaced` on every call, with `by` (the new phone's name) and a
`message`. An app that doesn't know the code treats it as any `401`: signed out. A push already
waiting for the lock when the takeover commits is refused the same way and writes nothing.

Accounts with several phones from before keep them until a phone signs in with `takeOver`.

**What the phone does in a replace** (Kharcha Paani's `SyncEngine.replaceSync`). It asks first, on a
sheet that names the other phone and what this phone holds of its own. With data of its own
(transactions, or accounts, loans, people, budgets, goals, its own categories, its trash: anything
beyond what a new install makes) it writes a backup file with the app's exporter, holding the whole
trash (`wholeTrash`: hand-typed deleted rows too, which a normal backup leaves out), reads it back
(live rows plus every deleted row), and copies it to `Download/Kharcha Paani`; if that fails it stops before signing in. With the backup it
keeps a fingerprint of its synced rows. After the sign-in it marks the replace as pending and turns
capture off, so nothing it holds is queued. Its next sync downloads every page first; a lost
connection leaves its data as it was and the next run starts over.

Right before the replace transaction, and again inside it, the phone compares its rows with the
fingerprint. When something changed since the backup (typed by hand, an SMS that came in), it saves
and reads back a new backup first and shows that one; if that can't be saved nothing is replaced and
the next run tries again. Then one database transaction empties the synced tables, the ids and the
outbox, writes the account's rows (a trashed transaction's tombstone as the row in its trash,
`is_deleted` and its `DELETED_` hash), and clears the pending mark; a crash before the commit leaves
the old data. A row it can't write is left out on a second try instead of stopping the rest, and
counted for the finished note; when more than 5% can't be written, nothing is replaced and the
phone says the app needs an update. The same commit stores the account's settings and a mark for
the step after it: the settings are applied right after the commit (or at the start of the next
run, before anything goes up), and the widgets refresh and the SMS scan (adding only messages no row
has, deleted ones included) start at the end of every run until they have, whatever that run's
outcome. Only then does it push or pull as usual. What doesn't sync (AI chat, receipt photos, the
app's own settings) stays. A restore from a backup file or a cloud backup waits while a replace is pending, with the same words in both.

## Auth

Every `/api/sync/*` call except `config`, `pair` and `sign-in` needs:

```http
Authorization: Bearer pws_<43 characters>
```

A missing, malformed, unknown or revoked token answers `401 unauthorized` (`401 replaced` when another phone took over) (with `WWW-Authenticate:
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
  "seenRev": 1705,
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
| `seenRev` | no | The cursor the phone has stored: it has written everything up to this rev. It tells an edit of what the phone was sent from one that crosses it ([Conflicts](#conflicts)). Leave it out when it isn't true of every row in the batch. A value that isn't a whole number from 0 to the user's latest rev is ignored; the push still applies. |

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
    conflict (unless it holds the same content) and not applied. The phone should pull to get the winner.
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
- Store the cursor **after** writing the page's rows. A push's `seenRev` and the next pull's `since` tell the
  server what the phone has; the server uses them to tell conflicts (below).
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
             "lastPushRev": 1842, "lastPullRev": 1705, "signInMethod": "google"},
  "account": {"email": "someone@example.test", "name": "Someone"},
  "tables": {"transactions": {"live": 20412, "deleted": 37}, "preferences": {"live": 1, "deleted": 0}},
  "conflicts": 2
}
```

- `rev`: the user's latest rev. `lastPushRev`: the user's rev after this device's last push.
  `lastPullRev`: the highest `since` this device has pulled from. `lastSeenAt`: the last authenticated
  call (updated at most once a minute).
- `signInMethod`: `code`, `password` or `google`. `account`: whose data this is, for the phone's Sync
  screen ("Signed in as …").
- `tables`: rows on the server per table, for the phone's Sync screen. Tables with no rows are missing.
- `conflicts`: losing versions kept on the server (last 30 days).

## Unpair

```http
POST /api/sync/unpair
Authorization: Bearer pws_…
```

The phone unpairs itself (its own Settings → Sync → Unpair): answer `200 {"ok": true}`, and the token
gets `401` from then on, exactly as an unpair on the site. No body. A phone should forget its token
whatever the answer; the site's Settings → Phone still lists the phone if the call never arrived.

## Conflicts

**Last write wins, per row.** A change wins over the version the server holds when its `changedAt` is
later; on a tie, the one with the larger device id wins (device ids compared as lower-case strings; the
import's and the web's `null` counts as the empty string, the smallest). The same device's own later
write always replaces its earlier one on a tie.

The version that loses is kept in `sync_conflicts` for 30 days (table, sync id, data, `changedAt`, device,
when it lost), so nothing is lost silently:

- a `stale` change (it lost on arrival) is logged, unless it holds the same content as the winner;
- a winning change that overwrites a **different device's** version that this device hadn't pulled yet
  (its rev is above both the device's highest `since` and the push's `seenRev`) logs that overwritten
  version — unless the two hold the same content, or the overwritten version is an import's seed row.

**What the phone sends as `seenRev`.** The cursor alone lags: `since` only moves with the *next* pull, so
without `seenRev` (an older phone) a row the phone was just sent counts as unseen, and giving a site-made row its
id is logged as a conflict. The phone (`SyncEngine`) sends:

- in a normal run, the stored cursor: before the pull the last run's, after it the one stored with the last page;
- in a full sync (first sign-in, a restore, `cursor_ahead`), where no cursor is stored yet, the `nextSince` its
  pull ended at, once every page is written;
- **nothing for a row whose pulled version it didn't take**: a newer edit here was waiting, the row couldn't be
  written, or a first sync kept the phone's own row. Those go in batches of their own, also when a later run sends
  them, so the version they replace is still logged.

The batch id covers only the changes, so a retry after a lost answer gets the first answer whatever its `seenRev`.

There is no merge of fields: the whole row wins or loses. The site lists the log on **Settings → Phone →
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
A push isn't checked against the links; only the site's own edits re-derive the totals ([Money back](#money-back)).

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
- A phone whose first sync finds another phone's rows keeps their ids and numbers **its own new rows from a range
  of its own** (a random whole million below 2^31, `SyncEngine.reserveIds`), so two phones never give two new
  rows the same id. Rows it already had before joining are not renumbered: a phone with data of its own must not
  join an account that holds another phone's (rows with the same id would be taken for the same row).
  This is why a new phone replaces its data instead ([One phone](#one-phone)): with one phone at a time the
  phone signed in is the id authority.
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

A phone with **no transactions** (a new install) is the exception: its categories, profiles and settings are
only the app's defaults, so before pushing it takes the account's version of every row it has under the same
key, and the account's `preferences`. Pushing its own as "now" would undo what another phone changed.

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
| Move to trash | A `delete` whose tombstone keeps the row with `isDeleted: true`, the hash prefixed `DELETED_<id>_` and `updatedAt` (`softDeleteTransaction`); the phone applies it as a move to its trash. Plus its [balance rows](#balance-rows) (`deleteWithBalanceShift`) and the [money back](#money-back) on the other side of its links |
| Restore | An `upsert` of that row with `isDeleted: false`, its hash kept (`undoDeleteTransaction`). Plus its [balance rows](#balance-rows) (`restoreWithBalanceShift`) and its [money back](#money-back). `lentSharesTotal` is worked out from its live `loan_shares` again (`writeKeepingSplit`) |
| Add a transaction | A manual entry with no `id`: `bankName` "Manual Entry" unless an account is picked, `transactionHash` = MD5 of `MANUAL_<amount>_<merchant>_<date-time as LocalDateTime.toString()>` (`AddTransactionUseCase`), refused if that hash exists. With an account picked, plus its [balance rows](#balance-rows) (`insertTransactionWithBalance`) |
| Add a category | No `id`, not built in, `displayOrder` 999 (`createCategory`) |
| Edit a category | Name, colour, kind (a built-in keeps its kind and gets `systemName` pinned). A new name also rewrites, each as its own change, every row naming the old one (`renameReferences`, `RuleRepository.renameCategory`): transactions' `category` and `budgetCategory` (with `updatedAt`), splits, budget allocations (merged into one already named the new name in the same budget), budget month snapshots, merchant mappings, recurring entries, subscriptions and rules. Trashed transactions are renamed in their tombstones, with no new rev |
| Settle up with a person (People → a person → Settle up) | Each of their open loans (`personId`, or the loans' `personName` when they have none) with `status: "SETTLED"`, `remainingAmount: "0"`, `settledAt` and `updatedAt` now, nothing else changed (`LoansViewModel.settleUp` → `LoanDao.settleLoans`). No repayment, balance row or loan event, as on the phone; split shares and bills others paid stay. What was still owed to you is forgiven and counts as spent in the cycle it was settled in, as on the phone (#938) |
| Settle one loan (a person's page → Settle on a loan, a split share or a bill they paid) | That loan only, written as Settle up writes each (`LoanRepository.settleLoan`): `status: "SETTLED"`, `remainingAmount: "0"`, `settledAt` and `updatedAt` now. The page sends the loan's `updatedAt` it showed: a loan settled or changed since is refused (409). A loan holds every share and bill paid for you with that person in its currency (`saveSplit`), so settling it settles those bills too; the confirm names them |
| Use a conflict's version | That version, as an edit made now. For a transaction or a `refund_links` row, plus its [money back](#money-back) |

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

- **Two sides add to one account before seeing each other:** both write the account's balance, and the later write
  wins, so it counts only one of the two transactions. After a pull that brought transactions or balance rows the
  phone puts each manual account with an `OPENING` row back to opening + the signed sum
  (`AccountBalanceRepository.settleManualBalances`) and pushes the row if that changed it. An SMS-tracked
  account's balance can't be worked out again: it stays off by that transaction until the bank's next stated balance.

### Money back

Trashing, restoring or "Use this version" on a transaction with `refund_links` re-derives the totals on
both sides of its links, as the phone's `RefundLinkDao.syncWithCounterparts` does (the site's port is
`src/server/sync/money-back.ts`), in the **same batch**:

- `refundedTotal` (a purchase) and `refundLinkedTotal` (an incoming row) are the sum of the row's links whose
  other side is live, and null when there are none. They are always worked out from the links, never added to
  or taken from.
- A trashed row has neither (null in its tombstone). Its links stay, and count again once it is restored.
- The other side is an `upsert` with only its total and `updatedAt` changed, and only when the total differs. One
  that is in the trash itself isn't written; its own restore works it out.
- A restored row first loses the links that no longer fit, as in `dropBrokenLinks` (a `delete` of the
  `refund_links` row): the two rows' currencies differ, either side has another type, a loan, a split, a transfer
  pair, a budget impact or a goal, or a row's live links add up to more than its amount.

A phone writes these rows as they come. A phone's own newer edit of one side can beat the site's version of it
and bring an older total along, so after a pull the phone re-derives the totals of every pulled transaction with
links, and of their other sides (`SyncEngine.settleMoneyBack`). That writes, and pushes, only a total that differs.

## Activity

The site keeps a log of what the person changed, on any device or on the site, one entry per action
(`src/server/sync/activity.ts`; the plan is `docs/activity-log-plan.md` at the repository root). It is written
in the same transaction as each push or site edit, only for changes that won and changed something, so a
batch sent again logs nothing. A phone's first sync (a device that has never pulled from a cursor above 0 and
sends no `seenRev`), or a push that would list more than 100 entries, is one summary line per device instead;
so is a backup import. Entries are kept 1 year. SMS text is never copied into them.

### List

```http
GET /api/sync/activity?before=<id>&limit=50&device=<deviceId|web>&kind=add|change|delete&hideSms=1&tbl=transactions&syncId=<uuid>
Authorization: Bearer pws_…
```

All parameters are optional. `limit` is 1–100 (default 50). `before` is the `nextBefore` of the last page.
`device=web` is the site's own edits and imports. `tbl` and `syncId` give one row's history.

```json
{"entries": [{
   "id": 812, "at": "2026-12-15T08:35:00.000Z", "deviceId": "4f1d…", "deviceName": "Pixel 9",
   "kind": "change", "action": "changed", "tbl": "transactions", "syncId": "…", "label": "Example Cafe", "fromSms": false,
   "info": {"amount": "12.50", "currency": "EUR", "type": "EXPENSE", "category": "Travel", "dateTime": "2026-12-14T13:10:00",
            "fields": {"category": ["Food", "Travel"]}, "also": ["balance"]},
   "undoOf": null, "undoneBy": null, "undone": false, "undo": "available",
   "row": {"pageId": 42, "trashed": false}}],
 "nextBefore": 790, "hasMore": true}
```

- Newest first. `deviceId` null with `deviceName` null: the website. `deviceName` is the name the phone had
  then, kept after it is unpaired.
- `kind`: `add`, `change`, `delete`, or `bulk` (a summary). `action`: `added`, `changed`, `trashed`,
  `restored`, `deleted`, `synced` (a sync summary: `info.rows`, `info.transactions`, `info.first`) or `imported`
  (`info.transactions`, `info.rows`).
- `info.fields`: only the fields that changed, `[before, after]`, bookkeeping (`updatedAt`, hashes, money-back
  totals) left out. A transaction's entries carry its `amount` and `currency` (always together; never add amounts of
  different currencies). Other rows' entries carry the row's `currency` when it has one (a loan's, an account's);
  show an amount only with it.
- `info.also`: what followed a transaction's entry, for one line each: `balance` ("Account balance updated too"),
  `moneyBack`, `loan`. `info.followers`: on a category rename, the rows that named it.
- `info.links` (on a transaction's `changed` entry): its category splits (`splits`: how many now, 0 when removed),
  tags (`tagsAdded`, `tagsRemoved`: names), people it is split with (`people`: how many now), money back
  (`moneyBack`: `[{amount, linked}]`, in the transaction's currency), goals (`goals`: `[{name, amount, currency,
  removed}]`), a split group (`group`: `{name, removed}`), a bill someone else paid (`paidBy`: `{amount, removed}`),
  a trip (`trip`: `{name, left}`). One entry per transaction, never one per link row.
- `tbl: "account_balances"`, `action: "changed"`: one per account, `info.account` is `[bankName, last4]` (as it was),
  `info.fields` the settings changed and `balance` (set by hand, in `info.currency`), `info.rows` how many rows
  the phone wrote. `info.guessed: true`: the rows couldn't tell whether the balance was set by hand (the plan,
  "Accounts").
- `info.plain: true`: a plain line for a table with no words of its own (`tbl` says which, `info.rows` how many):
  `preferences` reads "Settings changed". The full table-by-table list is in the plan, "What makes an entry".
- `info.byRepayment`: a loan settle that a repayment in the same batch made. `info.onLoan`: a transaction on a loan
  (its add or restore is view only).
- `fromSms`: a transaction added with SMS fields.
- `undo`: `available` (offer Undo), `undone` (offer Redo; `undoneBy` is the undo's entry), or `none` (with
  `reason`, text for a person). An undo's own entry has `undoOf` and `undo: "none"`: Redo lives on the entry it undid. `reason` is one short
  line; show it once, not under every entry.
- `row`: where a transaction is now (its page id, and whether it is in the trash), or null.
- Amounts are not masked: the phone masks them as it does its own while the person hides amounts.

### Undo and Redo

```http
POST /api/sync/activity/812/undo        (or /redo)
Authorization: Bearer pws_…
Content-Type: application/json

{"clientTime": "2026-12-15T14:05:30"}
```

`clientTime` is the phone's local time, for the rows' `updatedAt` (as a push's). The body may be empty.

- Answer `200 {"entry": {…the undo's own entry…}, "rev": 1850}`.
- An undo is an **edit made on the site** ([above](#edits-made-on-the-site)): written with `deviceId` null, with the
  same balance rows and money back as the site's Move to trash, Restore and Edit, so **the phone that asked gets it on
  its next pull too** (one pull, like any site edit). The log names that phone as the author.
- Undoable: a transaction added, moved to trash or restored (undo trashes or restores it); a transaction's category,
  note, merchant or "exclude from analytics"; a category's name, colour or kind (a name goes back on every row that
  named it); a loan's **settle** (ACTIVE → SETTLED): Undo opens it as the phone's `reopenLoan` does, with
  `remainingAmount` worked out from the linked transactions as they are now, and Redo settles it again. A settle a
  repayment made (`info.byRepayment`, or what is owed works out to zero now) and a repayment's change of only
  `remainingAmount` are view only. Everything else is view only for now.
- `409 undo_refused` with a `message` for the person when it isn't safe: the same fields changed again since, the row
  is gone or in (or out of) the trash, the transaction now has a split, a loan, money back, a transfer pair or a goal,
  the old category name is taken, the loan is open again or what is still owed can't be worked out, a settle a phone
  pushed is under 2 minutes old ("Still syncing: try again in a minute."; the list shows it as `undo: "none"` with
  that `reason`), the data was replaced by an import since, or it is undone already.
- `404 not_found`: no such entry for this user. `400 bad_request`: the body isn't a JSON object (max 16 KiB).

The site's own Undo and Redo are `POST /api/edits/activity/<id>/undo` and `/redo` (signed in, with the site's header).

## Limits

| What | Limit | When over |
|---|---|---|
| Changes per push | 1000 | `413 too_many_changes` |
| Push body | 8 MiB | `413 too_large` |
| One row (as JSON) | 64 KiB, nesting depth 16 | `rejected: too_large` / `invalid_row` |
| Pull page | `limit` ≤ 1000 rows (default 500), and 8 MiB of row data | page ends early, `hasMore: true` |
| Pairing body | 4 KiB | `400 bad_request` |
| Pairing tries | 10 per 15 minutes per address (the last `X-Forwarded-For` entry, as the site's proxy sets it) | `429 rate_limited` |
| Sign-in tries | 10 per 15 minutes per address (password and Google together); 5 wrong passwords per email per 15 minutes | `429 rate_limited` |
| Sign-in body | 16 KiB | `400 bad_request` |
| Working pairing codes | 3 per user, 10 minutes each, one use | the oldest stops working |
| Paired phones | 10 per user | `409 too_many_devices` |
| Conflict log | 30 days | deleted |
| Batch answers kept (idempotency) | at least 7 days | a retry is applied afresh |
| Activity log | 1 year; a page is at most 100 entries | deleted / `limit` held to 100 |

## Errors

Phone-facing errors are `{"error": "<code>", "message": "<text a person can read>"}`. Codes are stable;
messages may change.

| Status | `error` | When |
|---|---|---|
| 400 | `bad_request` | Body isn't UTF-8 JSON, isn't an object, or `changes` isn't a list |
| 400 | `bad_batch_id` | `batchId` missing or not 1–100 of `A–Z a–z 0–9 . _ : -` |
| 400 | `bad_since` / `bad_limit` | Pull parameters aren't whole numbers |
| 400 | `bad_before` / `bad_kind` / `bad_sync_id` | Activity parameters that can't be right |
| 404 | `not_found` | No such activity entry for this user |
| 409 | `undo_refused` | Undo or Redo isn't safe now; `message` says why |
| 400 | `code_invalid` | Pairing code wrong, used or expired (one answer for all three) |
| 401 | `unauthorized` | No token, a wrong one, or the phone was unpaired |
| 401 | `sign_in_failed` | Email and password don't match an account with a password |
| 401 | `google_token_invalid` / `google_email_unverified` | Google's ID token didn't check out, or its email isn't confirmed |
| 403 | `needs_invite` | No account for this Google account; sign up on the website with an invite |
| 404 | `google_off` | The site has no Google sign-in |
| 409 | `too_many_devices` | 10 phones already paired or signed in, or a sign-in without a `phoneKey` while another phone is signed in ([One phone](#one-phone)) |
| 409 | `phone_in_use` | Another phone is signed in; send again with `takeOver: true` ([One phone](#one-phone)) |
| 409 | `replaces_phone_data` | The phone's own transactions would be replaced; send again with `takeOver: true` after saving them |
| 401 | `replaced` | Another phone took over; `by` names it. Treat as `unauthorized` |
| 409 | `cursor_ahead` | `since` is past the user's latest rev: pull from 0 |
| 413 | `too_many_changes` / `too_large` | Over the push limits |
| 429 | `rate_limited` | Too many pairing or sign-in tries, or the email is locked; see `Retry-After` |
| 503 | `google_unavailable` | Google's keys couldn't be fetched; retry after `Retry-After` |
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

## Checking against a real site

The app's sync tests use a fake server. `LiveSiteSyncTest` (beside them) runs the same phone code over real HTTP
against this site, and is skipped unless it's given one. `scripts/live-site.mjs` starts the standalone production
build on a free localhost port with an empty temporary database, random secrets and a made-up first account, runs
a command with the address and account in its environment, then stops the site and deletes the data. From
`pennywise-web-app/` (`--build` makes the production build first; leave it out to reuse the last one):

```sh
node scripts/live-site.mjs --build "cd .. && ./gradlew :app:testStandardDebugUnitTest --tests *LiveSiteSyncTest --rerun"
```

On Windows write `.\gradlew.bat` for `./gradlew`. Production takes only a Postgres address, so the script serves
PGlite on one; the database engine is therefore not the deployed Postgres.
