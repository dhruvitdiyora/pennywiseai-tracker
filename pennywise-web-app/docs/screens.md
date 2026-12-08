# Screens

Each screen is a Server Component: it checks the owner (`requireOwner()`), then calls its view
model in `src/server/queries/`, which reads the snapshot and computes every figure with
`src/core`. Filters live in the URL, so a filtered page can be bookmarked or shared with yourself.
Amounts are formatted with `formatCurrency`, always with their currency; "Hide amounts" in the
nav is a cookie that masks them as `••••`.

- **Transactions** (`/transactions`, `/transactions/[id]`): search (merchant, description,
  reference, tags, merchant alias, amount), date range, type, category, account, currency, tag
  and profile, 50 a page, newest first. The phone's list rules: ignored accounts and their linked
  cards are left out; a split row under a category filter shows and totals only its share.
  Totals are per currency, never one figure; loans, lent shares and excluded rows are listed but
  not counted. `/api/transactions.csv` exports the same filtered list (every page) with plain
  decimal amounts, a currency column, and `'` before any cell a spreadsheet would run as a formula.
- **Accounts** (`/accounts`, `/accounts/[key]`): by type (bank, cards, cash and wallets,
  investments, property, loans), then the user's groups; "Not counted", "Not tracked" (ignored)
  and "Archived" apart; hidden accounts marked. An account page has its balance history and its
  transactions. Card bills come later.

- **Home** (`/`): net worth with its trend (6 months, 1 year, all), this cycle's income, spent
  (forgiven loans included) and net, the change from last cycle at the same point, counted
  accounts and recent transactions. `?profile=`, `?cur=` and `?unified=1` switch profile,
  currency and unified mode (every currency converted with the backup's stored rates; what has
  no rate is listed, never counted at face value). Defaults come from the backup's settings.
- **Analytics** (`/analytics`): this cycle, last cycle, 3, 6 or 12 months (from the start of the
  month) or a custom range; the type views; profile, currency and unified mode; a spending trend
  (by day up to two months, else by month), categories as a donut and a list (click one to
  filter), top merchants and a day heatmap. Every chart is plain SVG with a caption and a
  screen-reader table of the same figures.

Every screen starts with the "As of" line and has empty, loading and error states.

Figures are "as of" the backup's own date: "this cycle" is the cycle the phone was in when the
backup was made.

## Checked against the app

The query tests load `fixtures/golden/backup.json` through the real import and compare with
`expected.json`: the Transactions list's rows and totals for this cycle (`home.*`), every
account bucket and net worth figure (`networth.*`), Home's cycle figures native and unified
(`home.*`), its net worth and trend in every range and profile (`networth.*`,
`networthTrend.*`), and Analytics' rows, amounts and refunds by day for every view
(`analytics.*`). Analytics' headline and category totals aren't in the golden set (see
`golden.md`).

## Speed

The snapshot only changes on import, so the queries keep one in-memory copy per import
(`snapshot()` in `queries/common.ts`, keyed by the import's time). A test seeds 20,000
transactions; the list and a search each answer in well under 300 ms.
