# Screens

Each screen is a Server Component: it checks the owner (`requireOwner()`), then calls its view
model in `src/server/queries/`, which reads the snapshot and computes every figure with
`src/core`. Filters live in the URL, so a filtered page can be bookmarked or shared with yourself.
Amounts are formatted with `formatCurrency`, always with their currency; "Hide amounts" (Home's eye,
Settings, the rail) is a cookie that masks them as `••••`.

- **Transactions** (`/transactions`, `/transactions/[id]`): search (merchant, description,
  reference, tags, merchant alias, amount), date range, type, category, account, currency, tag
  and profile, 50 a page, newest first. The phone's list rules: ignored accounts and their linked
  cards are left out; a split row under a category filter shows and totals only its share.
  Totals are per currency, never one figure; loans, lent shares and excluded rows are listed but
  not counted. The person's own currency shows first, the others behind it. Each day's heading has its
  net, and what came in and went out when both did, as the phone's (`dayTotal`). `/api/transactions.csv` exports the same filtered list (every page) with plain
  decimal amounts, a currency column, and `'` before any cell a spreadsheet would run as a formula.
- **Accounts** (`/accounts`, `/accounts/[key]`): by type (bank, cards, cash and wallets,
  investments, property, loans), then the user's groups; "Not counted", "Not tracked" (ignored)
  and "Archived" apart; hidden accounts marked. An account page has the app's periods (7 or 30
  days, 3 or 6 months, a year, all time), which set its balance chart, its transactions and its totals: income, expenses
  and net in the account's currency (the display currency in unified mode, marked "est." when converted). As on the
  phone, every income and expense filed under the account counts there, loans and excluded rows too. Card bills come later.

- **Home** (`/`): net worth with its trend (6 months, 1 year, all), this cycle's income, spent
  (forgiven loans included) and net, the change from last cycle at the same point, counted
  accounts, recent transactions, what is owed, split groups and a grid of the last 18 weeks' spending
  (Analytics' own days). `?profile=`, `?cur=` and `?unified=1` switch profile,
  currency and unified mode (every currency converted with the backup's stored rates; what has
  no rate is listed, never counted at face value). Defaults come from the backup's settings.
- **Analytics** (`/analytics`): this cycle, last cycle, this financial year, 3, 6 or 12 months (from the start of the
  month) or a custom range; the type views; profile, currency and unified mode; a spending trend
  (by day up to two months, else by month), categories as a donut and a list (click one to
  filter), top merchants and a day heatmap. A cycle or a financial year is set against the
  five before it (`periods.ts`): a bar each, and the change from the one before, at the same day while the period is
  still running; both go while amounts are hidden. From a cycle's seventh day the spend views forecast its total and say
  when that is above the usual, the average of the last three. Every chart is plain SVG with a caption and a
  screen-reader table of the same figures.

Every screen has empty, loading and error states, and says what its data is "as of" when it came from
a phone or a backup file; an account kept on the site alone is always from now, so it doesn't.

Figures are "as of" the backup's own date: "this cycle" is the cycle the phone was in when the
backup was made.

## Getting around

- On a phone a floating dock has the four tabs: Home, Transactions, Accounts, Analytics (`nav-items.ts`). The other
  pages have a way back in their bar instead, as in the app. "+" floats above the dock at the top of a page, after
  any scroll up and at the end; it hides only while scrolling down (`add-visible.ts`, the app's own rule). Home's
  shortcuts and the bars of Home and Transactions have it too, and it shows whenever the keyboard reaches it.
- People opens from Home. Importing a backup, phones, sign-in methods, users and signing out are in Settings.
- From 1024px a rail down the left has the same places, and pages use two columns.
- A page has one header (`PageHeader`): its big title shrinks into the bar as the page scrolls. Home has the
  greeting on the cover picture.
- Menus and forms are the browser's modal `<dialog>`: a bottom sheet on a phone; on a wider screen a centred dialog,
  or a list beside its button, which `placeMenu` keeps inside the window.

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
