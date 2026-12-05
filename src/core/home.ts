/**
 * Home's cycle figures, put together as HomeViewModel puts them.
 *
 * The rules are each ported elsewhere; this is the order the ViewModel applies them in
 * (`presentation/home/HomeViewModel.kt`, the "Spent this cycle", settlement-loss and
 * previous-cycle collectors), which the golden test in the app repeats with the app's
 * own functions:
 * 1. the rows dated from the cycle's start to [today] (the date-range query),
 * 2. kept by [trackedRowsFilter] (profile, ignored accounts and their cards),
 * 3. cut to what counts and totalled per currency ([breakdownByCurrency]),
 * 4. plus LENT loans settled in the cycle, as forgiven spend ([settlementLossByCurrency]),
 * 5. and, for one figure, "Spent" converted with [convertedSpent].
 */
import { type Cycle, currentCycle, previousCycle } from "./cycle";
import type { LocalDate } from "./dates";
import { toLocalDate } from "./dates";
import type { Dec } from "./decimal";
import { type Breakdown, allForTotals, breakdownByCurrency, samePointCutoff } from "./ledger";
import { lentLoansSettledInPeriod, settlementLossByCurrency } from "./loans";
import type { BalanceRow, CardRow, LoanRow, LoanShareRow, TransactionRow } from "./rows";
import { between, trackedRowsFilter } from "./scope";

export interface HomeInput {
  transactions: readonly TransactionRow[];
  /** Every account's latest balance row ([latestBalances]). */
  latestBalances: readonly BalanceRow[];
  cards: readonly CardRow[];
  loans: readonly LoanRow[];
  loanShares?: readonly LoanShareRow[];
  /** The ignored accounts' keys, as stored. */
  ignored: Iterable<string>;
  /** null = all profiles. */
  profileId: number | null;
  countCreditAsExpense: boolean;
  cycleStartDay: number;
  /** The country whose weekend a last-working-day cycle skips. */
  weekendCountry?: string;
  today: LocalDate;
}

export interface CycleFigures {
  cycle: Cycle;
  /** The rows counted, before cutting (tracked, in the window). */
  tracked: TransactionRow[];
  breakdown: Map<string, Breakdown>;
  /** Forgiven loans settled in the cycle, per currency: part of "Spent". */
  forgiven: Map<string, Dec>;
}

/** This cycle, from its start to [today]. */
export function homeCycle(input: HomeInput): CycleFigures {
  const cycle = currentCycle(input.today, input.cycleStartDay, input.weekendCountry);
  const keep = trackedRowsFilter(input.profileId, input.latestBalances, input.ignored, input.cards);
  const tracked = between(input.transactions, cycle[0], input.today).filter(keep);
  const breakdown = breakdownByCurrency(allForTotals(tracked), input.countCreditAsExpense);
  const settled = lentLoansSettledInPeriod(input.loans, cycle[0], cycle[1]);
  const forgiven = settlementLossByCurrency(settled, input.transactions, keep, input.loanShares);
  return { cycle, tracked, breakdown, forgiven };
}

/** The previous cycle in full, and its spend up to the same point as [today] in this one. */
export function homePreviousCycle(input: HomeInput) {
  const current = currentCycle(input.today, input.cycleStartDay, input.weekendCountry);
  const previous = previousCycle(current, input.cycleStartDay, input.weekendCountry);
  const keep = trackedRowsFilter(input.profileId, input.latestBalances, input.ignored, input.cards);
  const rows = allForTotals(between(input.transactions, previous[0], previous[1]).filter(keep));
  const inRange = (start: LocalDate, end: LocalDate) => rows.filter((t) => {
    const d = toLocalDate(t.dateTime);
    return d >= start && d <= end;
  });
  const cutoff = samePointCutoff(previous, current[0], input.today);
  const settled = lentLoansSettledInPeriod(input.loans, previous[0], previous[1]);
  return {
    cycle: previous,
    cutoff,
    breakdown: breakdownByCurrency(inRange(previous[0], previous[1]), input.countCreditAsExpense),
    samePoint: breakdownByCurrency(inRange(previous[0], cutoff), input.countCreditAsExpense),
    forgiven: settlementLossByCurrency(settled, input.transactions, keep, input.loanShares),
  };
}
