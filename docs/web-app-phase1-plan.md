# PennyWise web app: phase 1 plan

Status: draft, 2026-12-03. Nothing built. Written against `feature/cashiro-port` 857fc33d.

## Goal

Upload a PennyWise backup to a server you run, then see Home, Transactions, Accounts
and Analytics in a browser, with the same figures as the phone. Read-only. The phone
app is not changed. (One test-only exporter is added, see "Same numbers".)

**Accepted 2026-12-03:** the data is stored readable on the user's own server.

Not in phase 1: sync, editing, budgets, subscriptions, loans/EMI screens, goals,
rewards, people/splits screens, AI, receipts, several users, native wrappers.

## Where and with what

- New repo `F:\projects\pennywise-web-app`, licence AGPL-3.0 (it ports PennyWise code).
- Same architecture as Pulse, but **no Pulse code is copied** (PolyForm Noncommercial).
- Next.js App Router, TypeScript strict, Tailwind, Recharts, Drizzle, Postgres,
  better-auth, zod, decimal.js, Vitest, Playwright, pnpm.
- This PC has Node 26 but no Docker, Postgres or pnpm on PATH. Development and tests use
  PGlite (Postgres in-process), so Docker is needed only on the VM. Enable pnpm first.
- Deploy: app + Postgres in Docker Compose, behind HTTPS. Use Tailscale for private access.

```
src/core/      pure TypeScript, no I/O: money, ledger, net worth, cycle, analytics
src/server/    db, backup import, auth, queries (one view model per screen)
src/components/ shells, cards, charts
src/app/       routes; pages call one query and compose components
fixtures/      synthetic backups and expected figures, no real data
```

## Importing a backup

1. Accept the plain `.pennywisebackup` JSON whose `_format` starts with
   `PennyWise Backup v1`. Reading encrypted cloud backups (`.pwenc`) is left out.
2. Parse with zod, following `docs/backup-format.md`: missing key = default, unknown key
   = ignored. Unknown enum values and bad rows are skipped and **counted on screen**.
   Cap the upload size. Parse in memory; never write or log the uploaded file.
3. Store an **allowlist** of tables and columns. Anything not listed is never saved:

| Stored | Never stored |
|---|---|
| transactions, splits, groups, categories, tags | `smsBody`, `smsSender`, `smsSource`, `unrecognized_sms`, `bank_notifications` |
| account balances, cards, profiles | `chat_messages`, `webhooks`, taught templates, learned senders, AI prompt |
| merchant aliases, exchange rates | rules and rule applications, receipt files |
| loans (needed for net worth and "Spent") | full `preferences`; only the keys below |

   Preferences kept: ignored and hidden accounts, budget cycle start day,
   credit-card-as-expense, count lent/borrowed, unified mode, display currency,
   selected profile, theme. Confirm the stored key names when building.
   `description`, `reference` and account notes are free text, so they are kept as data
   but never logged.
4. Each import is a full snapshot, replaced in one database transaction. A failed import
   leaves the previous data untouched. Keep only the last import (id, time, app version,
   row counts). Show "As of <backup time>" on every screen.
5. Keep the phone's row ids as `source_id`, plus `transactionHash` and `updatedAt`, so
   phase 2 can sync onto the same rows.

Amounts are Postgres `numeric` and `decimal.js`; never JS numbers. Dates are stored as
local date-times without a zone, as on the phone. The user's time zone decides "today".

## Same numbers as the phone

Ported to `src/core`, each from one Kotlin source:

| Rule | Kotlin source |
|---|---|
| Counted amount, splits shrinking in proportion | `data/ledger/TransactionFilters.kt` |
| Income, spend, net per currency; refunds; credit as expense | `data/ledger/PeriodTotals.kt` |
| Transfer pairs counted once | `data/ledger/TransferPairs.kt` |
| Net worth and its trend | `domain/spending/NetWorth.kt`, `NetWorthHistory.kt`, `NetWorthLoader.kt` |
| Cycle window | `domain/model/BudgetCycle.kt` |
| Profile, ignored and hidden account scoping | `trackedRowsFilter`, `filterTransactionsByProfile` |
| Forgiven loans in "Spent" | `LoanRepository.settlementLossByCurrency` |
| Analytics rows, refund netting, category totals | `AnalyticsViewModel` and its helpers |
| Minor-unit rounding and formatting | `MinorUnits`, `CurrencyFormatter` |

Rules that stay true: money always carries its currency; two currencies are never added;
an amount with no exchange rate is shown as left out, not counted at face value.

Proof: a JVM test in the Android repo builds a synthetic backup, runs the real Kotlin
functions, and writes `backup.json` + `expected.json`. Vitest must match every figure
exactly. Cases: INR+USD, refund, card spend on/off, transfer pair with fee, partial
loan, split bill, excluded row, deleted row, archived/hidden/ignored account, two
profiles, mid-month cycle start, JPY (no decimals), missing rate.
The Analytics total is private in a ViewModel. Its pure helpers are tested where they
are reachable; the rest is checked by comparing screens with the phone.

Card bills (`CardStatements.kt`) are **not** ported in phase 1: accounts show
outstanding and limit, not "bill due".

## Screens

Cashiro look: dark glass cards, large titles, light and dark, colour tokens from
`core/designsystem`, SN Pro only after its font licence is checked. Sidebar on desktop,
bottom bar on phones. A "hide amounts" toggle, like the app.

- **Home:** net worth hero with trend, this cycle's income/spent/net, change from last
  cycle at the same point, accounts, recent transactions, currency and profile switch.
- **Transactions:** search, filters (date, type, category, account, currency, tag),
  per-currency totals, paging, read-only detail, CSV export of the filtered list.
- **Accounts:** grouped like Manage Accounts, with "Not counted" and archived sections;
  account page with balance trend and its transactions.
- **Analytics:** period and type filters, spending trend, category donut and list,
  merchants, heatmap. Charts have text equivalents.
- **Import:** upload, result summary, delete all data.

Every screen has empty, loading and error states.

## Security

One owner account, created on first run using a setup token from `.env`; sign-up closes
after that. HTTP-only secure cookies, sign-in rate limit, CSRF protection on actions.
Every query and action checks the session itself. No analytics or third-party requests.
Strict CSP and `no-store` on data pages. Logs hold error codes and counts only.
Postgres is not exposed. Database backups are encrypted.

## Slices

Each one ends with typecheck, lint and tests passing, and one commit.

1. **Scaffold:** repo, PGlite, schema, auth, app shell, CI script.
   *Done when:* the owner can sign in and an unauthenticated request gets nothing.
2. **Import:** zod models, allowlist, snapshot replace, import screen.
   *Done when:* the v1.0–v1.3 fixtures load, a broken file changes nothing, and a test that
   plants marker text in every forbidden field finds none of it in the database or logs.
3. **Money core:** Kotlin exporter and TypeScript port.
   *Done when:* every golden case matches exactly. Screens do not start before this.
4. **Transactions and Accounts.**
   *Done when:* filters and per-currency totals are tested and a 20,000-row fixture
   answers list and search in under 300 ms on this PC.
5. **Home and Analytics.**
   *Done when:* figures match the golden set in both themes.
6. **Look and device pass:** 390 px and 1440 px, light and dark, next to phone screenshots,
   checking structure as well as styling; keyboard and screen-reader labels.
7. **Deploy and real check:** the user exports and uploads their own backup; net worth, cycle
   totals, top categories and account balances are compared with the phone.
   *Done when:* no unexplained difference.

Slices 1–6 need only synthetic data. Slice 7 needs the user: the VM, an address, and
uploading the real backup themselves.

## Risks

- **Schema is moving.** `feature/split-groups` is at 74 (bills others paid, pay-back) and
  the upstream merge also changes 72–74. The importer tolerates new fields, but the split
  maths changes "Spent". Build slice 3 against the branch used on the phone, and
  regenerate the golden files after each merge.
- **Figures drift later.** A Kotlin rule change is invisible to the web app until the
  golden files are regenerated; make that a step in the upstream-merge checklist.
- **Data goes stale** until phase 2, hence the "As of" label.

## Phase 2 entry point

Pair a phone by code and push changes to the same tables. Needs its own plan: webhooks
cover only some tables and one currency per profile, so they are a base, not the answer.
