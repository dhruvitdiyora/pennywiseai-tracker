# Split with people and groups: plan

Extends the split bill (#346): `loan_shares`, `transactions.lent_shares_total`,
`SplitRules`, `presentation/split`. Example: 500 split between 5 people is 100
each, and only 100 counts as your spending (`countedAmount()`).

## Decisions
- A group is a saved list of people (Flatmates, Goa trip). It is not a
  transaction group. Picking one copies its members into the bill, so editing a
  group later never changes past bills.
- A bill remembers the group it was split with, for the group page. Balances are
  per currency and never added across currencies.
- A loan merges all of a person's bills, so the group page shows shares split in
  the group and, separately, what each member owes you overall.
- Leftover minor units go to your part (existing rule): 100 / 3 is 33.33, 33.33
  and 33.34 for you.
- The people limit rises from 5 to 20, plus you.
- A bill paid by somebody else is an expense of your part only, with no account,
  and the same amount on a BORROWED loan to the payer. It is not linked through
  `transactions.loan_id` (that would stop it counting as spending);
  `borrowed_bills` holds the link and counts toward the loan's principal.
- Pay back: the app suggests, the user confirms, and the existing
  `recordRepayment` links the credit, so it does not count as income.
- Entry points: split sheet, Add screen, multi-select in the list, group page.
  The detail screen keeps its menu item.

## Schema (`forkSplitGroups()`, in the fork step 76 to 77)
New tables only: `people_groups`, `people_group_members`, `people_group_bills`,
`borrowed_bills`, all `CREATE ... IF NOT EXISTS`. Since the December 2026 merge
they are part of `forkSchema`, which the fork step 76 to 77 runs; the schema
stays 77. The split demo build folded them into its own 75; that database
upgrades through upstream's 75 to 76 and the same step and keeps its rows
(`ForkUpgradeTest`, `fork-schemas/split-75.json`).

## Backup
All four tables, FULL export only (people's names). Merge: a group is matched on
`uid` and the local one wins as it is; links whose transaction, person or loan
did not restore are skipped. REPLACE_ALL clears groups first.

## Merge safety
New code lives in new files. Existing files get a few lines each.

## Split vs money back (#1745), one model per bill
- Split with people: shares are loans; a friend paying their share back is a
  loan repayment. Such a bill can't take money back or be reimbursable.
- Reimbursable, or with money back linked: comes back whole through the
  money-back picker. It can't be split or be a bill somebody else paid.
- Paid by somebody else: you owe the payer; no money back, not reimbursable.
- The repository refuses each mix (`saveSplit`, `saveBorrowedBill`,
  `RefundLinkDao.canTakeMoneyBack`); the detail menu shows the blocked action
  with the reason. Pay-back suggestions skip money with money back linked.
- Card purchases (upstream #1754) split like expenses everywhere; "paid by"
  stays expense-only.
