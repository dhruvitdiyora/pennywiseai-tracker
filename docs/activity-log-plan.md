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

Built in `src/server/sync/activity-entries.ts`. Every synced table (`src/server/sync/tables.ts`) is in one of four
groups; nothing a person does on purpose vanishes silently, and anything without words of its own is a plain line.

| Table | Group | Listed as / why |
|---|---|---|
| `transactions` | listed | Added (or **Added from SMS** when it has SMS fields), Changed (the fields), Moved to trash, Restored, Deleted |
| `categories` | listed | Added, Changed (name / colour / kind), Deleted. A rename's rewritten rows follow it |
| `loans` | listed | Added, Changed, Deleted; "Settled up", "Paid off", "Opened again". A loan a split share or a bill someone else paid in the same batch points at follows that transaction's entry ("Loan updated too") |
| `people`, `budgets`, `goals`, `subscriptions`, `tags`, `rules`, `recurring_transactions`, `people_groups`, `cards` | listed | Added, Changed, Deleted, by name |
| `merchant_mappings`, `merchant_aliases` | listed | A merchant's category / name the person set, by merchant |
| `transaction_groups` | listed | Trips, by name |
| `profiles` | listed | By name |
| `exchange_rates` | listed when custom | A rate the person set (`isCustomRate`), "USD → INR". Fetched rates are the app's own: left out |
| `account_balances` | accounts | One entry per account (see below): **added**, **balance set by hand**, or its **settings**. Balance rows that follow a transaction or an SMS stay unlisted |
| `transaction_splits` | links | On its transaction: "Split into 3 categories" / "Category split removed" (counted from the live rows after the write) |
| `transaction_tag_cross_refs` | links | On its transaction: "Tags: +Trip −Work" |
| `loan_shares` | links | On its transaction: "Split with 2 people" / "Split with people removed" |
| `refund_links` | links | On the purchase: "Money back linked: ₹200" / "Money back unlinked: ₹200". The other side's totals follow |
| `goal_contributions` | links | With a transaction, on it: "Counted toward “New laptop”: $12". Without one (added by hand on the goal): a plain line |
| `people_group_bills` | links | On its transaction: "Split with group “Flatmates”" |
| `borrowed_bills` | links | On its transaction: "Paid by someone else: ₹100" |
| `trip_exclusions` | links | On its transaction (found by hash): "Left out of trip “Goa”" / "Back in trip “Goa”" |
| `budget_categories` | follow | Part of its budget's entry when the budget is in the batch, else a plain line "Budget categories changed" |
| `people_group_members` | follow | Part of its group's entry, else "Group members changed" |
| `loan_events` | follow | Part of its EMI plan's (`subscriptions`) entry, else "EMI plan changes" |
| `card_spend_goals` | follow | Part of its card's entry, else "Card reward goals changed" |
| `rule_applications` | left out | Written when a rule runs; the rule and the transaction's change are the entries |
| `reward_hints` | left out | Learned when the person confirms a reward on a transaction, whose change is the entry |
| `budget_month_snapshots`, `budget_category_month_snapshots` | left out | The app's month-end copies |
| `unrecognized_sms` | left out | SMS the parser couldn't read: the app's, and SMS text never goes in the log |
| `preferences` | plain line | "Settings changed" (only when something a person sees changed) |

A link row on a transaction added, trashed or deleted in the same batch is part of that entry. A link row whose
transaction the site doesn't hold is a plain line ("Transaction details changed"). An entry with links is view only:
"Change the split, tags or links on your phone."

**Accounts** (`account_balances`; the phone keys every account by bank name and last 4 digits, and writes a setting on
every row of the account, `AccountBalanceDao.setAccountHidden` and the like):

- **Added**: the first rows of an account the site didn't hold.
- **Settings**: name (bank name or alias), hidden, archived, group, net worth, card limit, statement and due day, bill
  amount, low-balance alert, icon, note, profile, currency, type. The fields changed, each once, however many rows
  carry it; a new row (`MANUAL`/`OPENING`) is compared with the account's newest row. A setting that arrives in
  several batches (an account with more than 500 rows) from the same device within 30 minutes, with the same new
  values, is one entry. The type set by the app when it first learns it (null → a type), and a card limit moved with a
  transaction, are not settings.
- **Balance set by hand** ("Update balance"): one entry, "Balance: $1,500.75 → $1,800", in the account's currency.
  The phone pushes everything pending in one sync, so Update balance and any SMS before the next sync arrive
  together; the account's own rows tell them apart (`setByHand` in `activity-entries.ts`), as
  `AccountBalanceRepository` writes them:
  - `setManualCurrentBalance` (an account kept by hand): its existing `OPENING` row's balance moves, and the `MANUAL`
    row with it: **set by hand**;
  - `setCurrentBalance` on an SMS-tracked account: a **new** `MANUAL` row, and the account has no `OPENING` row (a
    card's or loan's doesn't count): **set by hand**;
  - `recomputeManualBalance` / `settleManualBalances` (a transaction, or after a sync): only the `MANUAL` row moves,
    or is first written on an account with an `OPENING` row: **follows**, in whatever batch it comes;
  - `anchorManualBalanceToSms` (a wallet SMS): `OPENING` and `MANUAL` move, but the `MANUAL` row is stamped 1 ns after
    the SMS's own balance row on that account (written just before it, in this batch or an earlier one) and holds the
    same balance: **follows**;
  - `ensureManualOpening` (a **new** `OPENING` row) runs during either kind, so the rows can't tell: for that account
    only, the old rule: set by hand unless the batch has a transaction on it or an SMS. Such an entry is marked
    `info.guessed`, and a batch from the same device within 2 minutes with a transaction on that account (or an SMS)
    takes its "balance" off again (the phone sends `account_balances` before `transactions`).
  A wallet SMS after Update balance in the same sync leaves the rows as the SMS wrote them, so nothing is listed:
  the SMS's balance replaced the one typed. The site's own writes (`balances.ts`: `TRANSACTION` rows, a new
  `OPENING` row, the `MANUAL` row moved or first written) and a new account (`start.ts`) have the same shapes and are
  never set by hand.
- **Follow**: rows written with a transaction or an SMS (`TRANSACTION` / `SMS_BALANCE` / `CARD_LINK` rows, and the
  balance moves above); a transaction's entry says "Account balance updated too" when they are in its batch.
- All view only: "Change the account back on your phone."

Rows that only follow from another change belong to that change's entry and are never listed alone; a transaction's
entry says so in one line, "Account balance updated too", "Money back updated too" or "Loan updated too"
(`info.also`):

- balance rows (`account_balances`) of the transaction's account written in the same batch;
- money-back totals on the other side (a transaction whose only changes are `refundedTotal`, `refundLinkedTotal`,
  `updatedAt`);
- the hundreds of rows a **category rename** rewrites (transactions, splits, budgets, rules…): one entry,
  "Category: Food → Meals", with "And 240 rows that named it" (`info.followers`).

Several transactions in one push are separate entries.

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
| Loan settled (Settle up, or Settle on one loan; ACTIVE → SETTLED) | Opens it as the phone's `LoanRepository.reopenLoan` does (see "Loans" below) | Yes |
| Loan paid off by a repayment, or a repayment's new "amount left" | — | View only: remove the repayment on the phone |
| Transaction added or restored while on a loan (a repayment, or the money lent) | — | View only (`info.onLoan`): trashing it would leave the loan wrong |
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
- **A settle a phone pushed can't be undone for its first 2 minutes** (`SETTLE_WAIT_MS`), in the list and at Undo:
  "Still syncing: try again in a minute." The repayment that paid it off may be on its way in the next batch. A
  settle made on the site is not affected.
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

## The phone's screen (built)

Built on `feature/phone-activity-trash` (December 2026). The code: `data/sync/ChangeHistoryRepository.kt`, the
`activity` and `undo` calls in `SyncApi.kt`, and `presentation/changehistory/`.

- **Name:** **Change history** everywhere, as Home's heatmap card is already "Activity". A transaction's own list is
  **History**.
- **Where:** a row under the signed-in card on the Sync page, the "…" menu in Transactions (beside Trash), and
  History in a transaction's detail menu (`tbl=transactions&syncId=<its sync id>`). A transaction that hasn't synced
  yet says so instead of asking.
- **Reads with the sync sign-in:** the token goes only into the Authorization header, as for push and pull.
- **States, each its own card:** not signed in (opens Sync), never synced (Sync now; the list loads once the first sync
  finishes), signed out by the website (a 401 stops sync as a run's 401 does: `SyncEngine.signedOutBySite`), offline
  with nothing loaded, an error with the site's code, empty, nothing matching the filters ("Show everything"), and a
  website from before the log (Next.js's own 404 page, code `http_404`): "The website doesn't keep a change history
  yet".
- **Offline after a page loaded:** the page stays (in memory only, no Room table) with "This is what loaded at 14:05";
  Undo is off and Load more waits.
- **Changes waiting to sync:** a card with the count; Undo syncs them first.
- **Undo and Redo:** a confirm dialog with the website's words for what will happen, then: sync (push and pull), check
  `sync_outbox` is empty, `POST /api/sync/activity/<id>/undo|redo` with the phone's local time, then sync again so the
  phone has the change at once. If the first sync fails or a row is still waiting, nothing is undone ("Changes on this
  phone haven't synced yet…"). A refusal shows the site's `message`; `404` reads "The website no longer has this
  change". No button on a view-only entry; its `reason` shows once, not under every entry it applies to.
- **Words:** a port of the website's `activity-text.ts` (`presentation/changehistory/ActivityText.kt`), English strings
  in `values/strings_change_history.xml`. Amounts always with their currency and masked while amounts are hidden. A
  kind, table or field it doesn't know reads as a plain line. A field whose name mentions SMS only says it changed.
- **Filters:** Device (All devices, Website, and the devices seen in what loaded, since the API gives no list; this
  phone marked "(this phone)"), Kind (All, Added, Changed, Deleted), Hide SMS. Load more uses `nextBefore`.
- **Look:** Cashiro: `PennyWiseScaffold`, day headings as in Transactions, grouped glass rows, the coloured dot (income
  colour for add, loan blue for change, expense colour for delete, outline for a summary), Iconax Undo and Redo arrows.
- **No Room schema change.** The F-Droid flavour has sync and builds with this.
- One phone per account (coming): the log keeps each old phone's name, so entries from a signed-out phone still read
  "Pixel 7".

## The phone's Trash (built)

The website already has Restore for rows it moved to its trash; the phone now has its own page. Its rows are the ones
with `is_deleted = 1`, so rows the website trashed show there after a pull, and a restore on the phone goes up as an
upsert that wins over the site's delete (the site logs it as "Restored from trash"). See
`docs/cashiro-port-decisions.md`, "Phone Trash and Change history".

## Website (built)

- **Activity** page at `/settings/activity` (Settings → Your data → Activity; also in the Transactions "…" menu): day
  headings, device / kind / "Hide from SMS" filters, Load more, empty state, Undo with a confirm dialog that says what
  will happen, Redo, a link to the transaction.
- A transaction's page has a **History** section with its own entries.
- Amounts always with their currency, masked while amounts are hidden.
