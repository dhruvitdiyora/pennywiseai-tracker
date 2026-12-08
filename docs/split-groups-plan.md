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

## Schema (73 to 74, `forkSplitGroups()`)
73 is on a real install, so it is frozen. This is a new guarded step with new
tables only: `people_groups`, `people_group_members`, `people_group_bills`,
`borrowed_bills`. At the next upstream merge (upstream is at 74 already) it is
renumbered on top of upstream with the other fork steps.

## Backup
All four tables, FULL export only (people's names). Merge: a group is matched on
`uid` and the local one wins as it is; links whose transaction, person or loan
did not restore are skipped. REPLACE_ALL clears groups first.

## Merge safety
New code lives in new files. Existing files get a few lines each.
