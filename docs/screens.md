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

Figures are "as of" the backup's own date: "this cycle" is the cycle the phone was in when the
backup was made.

## Speed

The snapshot only changes on import, so the queries keep one in-memory copy per import
(`snapshot()` in `queries/common.ts`, keyed by the import's time). A test seeds 20,000
transactions; the list and a search each answer in well under 300 ms.
