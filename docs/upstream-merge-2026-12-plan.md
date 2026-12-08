# Upstream merge, December 2026: plan

Target: upstream/main `b6abb907` (144 commits since `31d071ef`), pinned; later
commits wait for the next merge. Base: `feature/cashiro-port` (`857fc33d` when
written; rebase the empty merge branch onto the current tip before starting).
Work in `../pw-merge` on `merge/upstream-2026-12-02`. Nothing is pushed.
Rule: upstream behaviour wins, Cashiro visuals win. All features free.
Out of scope: `feature/split-groups`, which goes on top afterwards.

## Database: one fork version on top of upstream

Both sides used 72 and 73 for different things. Upstream is now 74.

| From | Step |
|---|---|
| 71→72, 72→73, 73→74 | upstream's, with upstream's exported 72/73/74.json |
| 74→75 | the whole fork schema: `forkPeople`, `forkCardRewards`, `forkLoanTerms`, `forkLoanEvents`, `forkAccountOptions` |

- The fork's own 71→72 and 72→73 steps and JSON files are removed.
- Ambiguity: a database at 72 or 73 may be fork or upstream. Before upstream's
  73→74 body, heal what a fork database lacks: `transactions.reimbursement_status`,
  `transactions.reimbursed_by_id`, `transaction_groups.trip_start` / `trip_end`,
  and `trip_exclusions` with its indices. Same idea as `healForkTransferPairs`.
  A fork 72 also passes through upstream's 72→73 auto-migration, so the heal and
  that step must not collide.
- 74→75 stays guarded (`IF NOT EXISTS`, `hasColumn`), so it is safe for a fork 73.
- Upstream's 73→74 rewrites manual accounts' opening balances. It must use the
  fork's balance rules, or the shown balances move. Compare every account's
  balance before and after.
- 75 is NOT frozen until the real app takes it. If split lands first, its tables
  join 74→75. The split `.preview` at 74 holds demo data: reinstall it.
- Next collision (upstream reaches 75): heal again and move the fork step up one.
- Backups: every new field has a default on both sides. Old fork backups (v73)
  must restore.

Upgrade tests, each compared with the exported identity hash, rows kept:
upstream 71 → 75, fork 72 → 75, fork 73 → 75, upstream 73 → 75, upstream 74 → 75,
fresh install. Keep the old fork 72/73 schemas as test fixtures only. Then
`Api26_Migration`, fork 73 → 75.

## Merge in stages

Separate merge commits, each compiled and tested before the next. `rerere` on
for this worktree only.

| # | Up to | Commits | Content |
|---|---|---|---|
| 1 | `8103011d` | 1 | the redesign alone (125 conflicts if merged now) |
| 2 | `5c086731` | 20 | post-redesign fixes, 2.27.0 |
| 3 | `b0a2ce43` | 49 | widgets, reimbursements, settings search, challenges |
| 4 | `a2eaa4c1` | 18 | backup encryption, analytics tag filter, trips |
| 5 | `ee0c2277` | 37 | trips follow-ups, balances, transfers, quick add |
| 6 | `b6abb907` | 19 | form sheets, icon picker, chart selection, scan fixes |

Merged in one go, all 144 conflict in 205 files. Schema work happens in the
stage that brings each upstream version; the fork step moves with it.

Gates per stage: compile, unit tests (Gradle init script: heap 3g, forkEvery
150), androidTest sources compile. Judge against the known Windows failures.
Never run spotlessApply. Never hand-edit versions or changelogs.

## What to take

| Area | Decision |
|---|---|
| Plan (Budgets, Bills, Goals, Challenges) | take as a screen opened from Planning, Cashiro styled; no bottom-bar tab |
| Home top | keep ours |
| Home shortcuts and their Edit home chips | take |
| Home accounts | keep ours, add unused card limit |
| Accounts totals (in accounts / owed on cards) | take; respect "not counted", hidden and archived |
| Account cards | keep ours, add the Estimated note |
| Transactions | keep ours, add in/out per day |
| Detail | keep the receipt; take behaviour fixes |
| Needs a category | take the row label; keep initials and category icons |
| Reimbursements | take |
| Trips | take, free |
| Add | keep full screen; + opens quick add, More details opens the full screen; take suggestions, sums in fields |
| Analytics | keep donut and summary; add period bars, tag filter, removable filters |
| Settings | keep our list; add search |
| Rules | take WHEN/THEN and set-account picker |
| Calendar, Achievements, Categories | keep ours; take behaviour fixes |
| Category icons (#1593, #1607-#1609) | keep our illustrated icons and picker; show them in the new places |
| Form sheets (#1592) | take the flow on our shared sheet |
| Chart selection (#1617) | take on our charts |
| Appearance | keep ours; no tab chooser |
| Bottom bar | unchanged: Home, Transactions, Analytics, chat |
| Bank logos, encrypted backup, CSV export, Tasker intent, widgets | take |
| Celebrations | take the small ones |
| Owl reactions | leave out |
| Pro, upgrade row, gates, billing | leave out |
| Parser, scan, balance, transfer, duplicate, rules, AI access fixes | take all |
| iOS, web, relay, translations | take upstream's |

Screens that were not in the first table:

| Screen | Decision |
|---|---|
| Money insights | keep our layout, name and order; take new figures (balance until payday, weekly guess) and their fixes |
| Reviews | keep ours: it already has What changed most, PDF and share (checked 2026-12-03); take behaviour fixes |
| More options | keep our list and icons; drop entries only if they moved to Plan or Settings |
| Ask (chat) | keep our look; take behaviour (budgets/goals answers, memory, rollover fix) |
| Loans, goal and budget detail, groups, widgets | keep our look; compare on the emulator after the stage that touches them |

Reimbursements and split pay-back overlap ("What paid it back?"). This merge
takes reimbursements as they are; the overlap is settled when split lands.

## Checks before it counts as done

1. `./init.sh app` and `./init.sh parser`, compared with the known failures.
2. Upgrade tests above, plus a v73 backup restore.
3. Emulator, demo data, light and dark: every row of both tables. Look for
   duplicate cards and Home vs Edit home mismatches, not only styling.
4. Grep: no Pro gates, billing or paywall; no currency-less totals.
5. Update `docs/cashiro-port-decisions.md` and `docs/database-migrations.md`.
6. Show the user the result before fast-forwarding `feature/cashiro-port`.
7. Real phone last: install over the real app only after all of the above passes
   and `feature/cashiro-port` has it. The user allows using its data (Sprouts can
   be imported again), so no export is required first. That import would not bring
   back later SMS rows and edits, so stop at the first failed upgrade; don't
   uninstall or clear data. Compare row counts and account balances.

## Usage limits (user, 2026-12-03)

- Use each 5-hour window up to 80%, then wait for its reset.
- After the weekly reset of 2026-12-03 (about 21:30 IST), use one 5-hour window,
  up to 80%, then stop and report.
- Check usage before every stage and before heavy steps; commit work that
  compiles before pausing.
- Opus 5.5 at medium effort. No parallel workers unless the user asks.
