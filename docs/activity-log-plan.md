# Activity log with Undo — plan

Status: website part built on `feature/activity-log` (2026-12-15); phone part not started. For the owner, and for
whoever builds the phone screen.

## What it is

One list of everything the person changed, on the website and on their phones, newest first under day headings.
Each entry is **one thing a person did**:

> **Category: Food → Travel** · Swiggy · ₹450 · 14:05 · Pixel 9 · [Undo]

It is stored on the website (Postgres), so the phone reads the same list. An entry that was undone shows
"Undone" and offers **Redo**.

What we do better than Sprouts' log:

| Sprouts | Ours |
|---|---|
| "Change transaction 400" | Says what changed, before → after, with the merchant and amount |
| "System data" rows | Bookkeeping rows (balances, money-back totals, loan shares, snapshots…) are never listed alone |
| A list of syncs that only counts changes | One entry per action; a sync is not an entry |

## Recording

- **Where:** inside `applyChanges` (`src/server/sync/sync.ts`), in the same database transaction, through one call to
  `recordActivity` (`src/server/sync/activity.ts`). Every write — a phone's push and the site's own edits — passes
  there, and it already knows each row's version before and after.
- **Only what won and changed something:** rows that were stale, rejected or held the same content take no new rev and
  are not logged. A push sent again gets its stored answer and writes nothing; one sent again after the 7 days is
  "same content" everywhere. Either way it logs nothing twice.
- **Who:** the device (its id, and its name at the time, kept in the entry, so an old phone's name still shows after it is
  signed out or replaced — devices are only ever revoked, never deleted), or "Website" for an edit made on the site.

### What makes an entry

| Table | Listed as |
|---|---|
| `transactions` | Added (or **Added from SMS** when it has SMS fields), Changed (the fields), Moved to trash, Restored, Deleted |
| `categories` | Added, Changed (name / colour / kind), Deleted |
| `loans`, `people`, `budgets`, `goals`, `subscriptions`, `tags`, `rules`, `recurring_transactions`, `people_groups`, `cards` | Added, Changed, Deleted, by name |
| `account_balances` | Only a **new account** (its first row, `OPENING` or a first `MANUAL`) |
| everything else | never alone |

Rows that only follow from another change belong to that change's entry and are never listed alone:

- balance rows (`account_balances`) written in the same batch as a transaction;
- money-back totals on the other side (a transaction whose only changes are `refundedTotal`, `refundLinkedTotal`,
  `updatedAt`), and `refund_links`;
- loan shares, splits, tag links, split-group bills and borrowed bills that point at a transaction in the batch;
- loan events of a loan in the batch;
- the hundreds of rows a **category rename** rewrites (transactions, splits, budgets, rules…): one entry,
  "Category: Food → Meals", with "and 240 rows that named it".

Several transactions in one push are separate entries. A batch's follower rows are counted on the entries they follow
("and 2 balance updates").

### Bulk: first sync, full sync, backup import

- A backup import (or **Start fresh**) is one line, "Backup imported: 2,340 transactions" / "Account started", with no
  Undo. Entries from before it can no longer be undone (the data was replaced).
- A push is **bulk** when the device has never pulled yet (its first sync) or when it would list more than 100 entries
  (a rescan of old SMS). Bulk pushes add to one summary line per device ("Pixel 9 synced 1,200 changes"), merged with that
  device's summary from the last 30 minutes, so a first sync in 10 batches is still one line. No Undo.

### SMS against personal

A transaction added with `smsBody` or `smsSender` set is "Added from SMS" (`fromSms`). A filter hides those. Later
changes to it by the person are ordinary entries.

### What is stored

Per entry: time, device, kind (`add` / `change` / `delete`), action (`added`, `changed`, `trashed`, `restored`,
`deleted`, `summary`, `import`), table and sync id, a label (merchant / name), the amount and currency (a transaction's),
the transaction's category and date, and for a change **only the fields that changed, before and after**. Bookkeeping
fields (`updatedAt`, `createdAt`, `transactionHash`, money-back totals) are left out, and **SMS text is never copied**
(`smsBody`, `smsSender` and `balanceAfter` are never stored; any value over 2,000 characters, the longest a note can be, is stored as empty). Plus follower counts, and
links between an undo and what it undid.

- **Kept 1 year**, then cleared in the existing per-user housekeeping (where `applyChanges` clears old conflicts).
- **Size:** an entry is ~350 bytes of JSON plus ~150 bytes of row and index. 5,000 transactions a year, each added and
  changed about once more, plus a few hundred other entries ≈ 11,000 entries ≈ **5–6 MB a year** per person.
- **"Delete my data"** (`deleteData`) deletes the log too; deleting the user removes it by `on delete cascade`.

## Undo

Undo is **a new change made now on the site**, through the same write path as the site's own edits (`webWrite`), so
balances, splits, money back and the phone follow exactly as they do for those edits. It never puts an old balance row
back. It returns only the fields that entry changed.

| Entry | Undo does | Undoable now |
|---|---|---|
| Transaction changed: category, note, merchant, "exclude from analytics" | Writes those fields back | Yes |
| Transaction changed: amount, type, account, currency, date, loan, split, transfer… | — | View only (balances would have to be moved; see below) |
| Transaction added (site, phone or SMS) | Moves it to trash (as Move to trash: balance and money back follow) | Yes |
| Transaction moved to trash | Restores it (as Restore) | Yes |
| Transaction restored | Moves it to trash again | Yes |
| Category changed (name, colour, kind) | Edits it back; a name goes back with every row that named it | Yes |
| Loan settled (Settle up, ACTIVE → SETTLED) | Opens it as the phone's `LoanRepository.reopenLoan` does (see "Loans" below) | Yes |
| Loan paid off by a repayment, or a repayment's new "amount left" | — | View only: remove the repayment on the phone |
| Loan opened again, or any other loan change | — | View only (Redo of an undone settle settles it again) |
| Anything else (added categories, people, budgets, rules, deleted rows of tables without a kept tombstone…) | — | View only |
| Import / sync summary | — | Never |

**Refused, with the reason shown**, when undo isn't safe — a wrong balance is worse than a missing button:

- a later change touched the same fields ("The category was changed again since: it is Shopping now");
- the row is gone, or in the trash (for a field change), or already back;
- the transaction now has a split, a loan, money back, a transfer pair or a goal contribution (for undoing an add /
  restore by trashing it);
- for a category: another category now has the old name, or the category is gone;
- the data was replaced by an import since;
- the row came from an import made before sync (the site doesn't hold it).

**Undo is itself logged** (an entry linked to the one it undid, "Undid: Category Food → Travel"), and the undone entry
offers **Redo**, which undoes the undo (with the same checks). Redo is logged the same way, so the chain can go on.

### Loans

A repayment writes the loan row (`remainingAmount`, and `status`/`settledAt` when it pays the loan off) and a
linked transaction, sometimes in different push batches (the phone sends `loans` before `transactions`). Putting the
old amount back would leave the repayment standing and the person owing money already paid. So:

- **Only a settle can be undone**, and it works like `reopenLoan`: status `ACTIVE`, `settledAt` null, and
  `remainingAmount` **worked out from the rows as they are now** (`src/server/sync/loan-left.ts`, a port of
  `remainingFor`: `originalAmount` minus what the live linked transactions repaid, each counting
  `loanContribution ?: amount`, by the loan's direction as it is now, so a loan that turned around since is worked out
  the way it runs now). Split-bill shares and bills someone else paid count through the stored principal, as on the
  phone. Loan events belong to EMI plans (`subscriptions`) and never touch a loan row. The figure is never copied
  from the log.
- **A settle a repayment made is view only.** It is marked when the repayment is in the same batch
  (`info.byRepayment`), and found when the list is read (or at Undo) when it came in an earlier or a later batch, or
  was linked after a Settle up: what is owed works out to zero. "A repayment paid it off: remove the repayment on your
  phone."
- A change of only `remainingAmount` (a repayment) is view only: "Remove the repayment on your phone instead."
- Undo refuses when the loan is open again already, or when the stored rows can't be read (no phone id, a direction
  it doesn't know, an amount that isn't a number): "Can't work out what is still owed: reopen it on your phone."
- **Redo** of an undone settle settles it again, as Settle up does (`settledLoan`).

Later, amount/type/account changes could become undoable by moving the balance as a trash + add of the two versions
would (`BalanceBook`), once that has its own tests against the phone.

## Conflicts page

Stays as it is: it shows versions that **lost** and never became the data, which an activity log can't hold (nothing
happened). Later, the Activity page can show a "2 conflicts" banner linking to it, and a used conflict version already
appears in Activity as a website change.

## Phone access (built)

Device token, the existing limits and error shapes (`docs/sync-protocol.md`, "Activity"):

- `GET /api/sync/activity?before=<id>&limit=<1-100>&device=<id|web>&kind=add|change|delete&hideSms=1&tbl=&syncId=`
  → `{entries: [...], nextBefore, hasMore}`.
- `POST /api/sync/activity/<id>/undo` and `/redo` → `{entry, rev}`; refused: `409 undo_refused` with the reason as
  `message`; `404 not_found`.

An undo made from the phone is an edit made on the site, logged with that phone as its author; the phone gets its rows on
its next pull like any site edit (one pull).

## The phone's screen (to build later)

- **Where:** Settings → Sync → **Activity** (beside Conflicts), and a "History" row on a transaction's detail screen
  (`tbl=transactions&syncId=`).
- **Signed out / never synced:** the row shows "Sign in to see what changed on all your devices" and opens sign-in.
- **Offline:** shows the last page it fetched (kept in memory only, no Room table) with "Offline — showing what was
  loaded at 14:05"; Undo is disabled with "Connect to undo".
- **Changes waiting to sync:** a banner "3 changes on this phone aren't synced yet; they'll show here after the next
  sync", and Undo first runs a sync (push), so undo works on the latest version.
- After an undo it runs a sync (pull), so the change lands at once.
- **No Room schema change:** the log lives on the server; the screen reads it from the API.
- The look: Cashiro list rows under day headings, the coloured dot per kind (green add, blue change, red delete), filter
  chips for device, kind and "Hide SMS".
- One phone per account (coming): the log keeps each old phone's name, so entries from a signed-out phone still read
  "Pixel 7".

## Website (built)

- **Activity** page at `/settings/activity` (Settings → Your data → Activity; also in the Transactions "…" menu): day
  headings, device / kind / "Hide from SMS" filters, Load more, empty state, Undo with a confirm dialog that says what
  will happen, Redo, a link to the transaction.
- A transaction's page has a **History** section with its own entries.
- Amounts always with their currency, masked while amounts are hidden.
