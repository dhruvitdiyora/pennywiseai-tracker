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
import { plusDays, toLocalDate } from "./dates";
import { type Dec, ZERO, divideToScale } from "./decimal";
import { type Breakdown, allForTotals, breakdownByCurrency, combinedBreakdown, convertedSpent, samePointCutoff } from "./ledger";
import { type Convert, convertedEstimate } from "./rates";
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

/** HomeViewModel.monthlyChangePercent: whole percent, HALF_UP; null when last is zero. */
export function monthlyChangePercent(current: Dec, last: Dec): number | null {
  if (last.isZero()) return null;
  return Number(divideToScale(current.minus(last).times(100), last, 0, "HALF_UP").toFixed());
}

export interface HomeFigures {
  currency: string;
  income: Dec;
  /** Expenses plus forgiven loans. */
  spent: Dec;
  /** Income − expenses − forgiven loans (currentMonthTotal). */
  net: Dec;
  /** Last cycle's expenses up to the same point. */
  lastSamePoint: Dec;
  /** spent − lastSamePoint. */
  change: Dec;
  changePercent: number | null;
  /** Unified mode: currencies with no rate into [currency], left out of a figure. */
  leftOut: string[];
}

/**
 * HomeViewModel.updateUIStateForCurrency, for "this cycle": [currency]'s own figures, or in
 * unified mode every currency converted into it (combinedBreakdown, convertedSpent and
 * combinedTotal, as the app does).
 */
export async function homeFigures(
  current: Pick<CycleFigures, "breakdown" | "forgiven">,
  previous: Pick<ReturnType<typeof homePreviousCycle>, "samePoint">,
  currency: string,
  unified: boolean,
  convert: Convert,
): Promise<HomeFigures> {
  if (!unified) {
    const b = current.breakdown.get(currency);
    const loss = current.forgiven.get(currency) ?? ZERO;
    const income = b?.income ?? ZERO;
    const spent = (b?.expenses ?? ZERO).plus(loss);
    const lastSamePoint = previous.samePoint.get(currency)?.expenses ?? ZERO;
    return {
      currency, income, spent, net: (b?.total ?? ZERO).minus(loss), lastSamePoint,
      change: spent.minus(lastSamePoint), changePercent: monthlyChangePercent(spent, lastSamePoint), leftOut: [],
    };
  }
  const combined = await combinedBreakdown(current.breakdown, currency, convert);
  const loss = await convertedEstimate(current.forgiven, currency, convert);
  const spent = await convertedSpent(new Map([...current.breakdown].map(([c, v]) => [c, v.expenses])), current.forgiven, currency, convert);
  const lastSamePoint = (await combinedBreakdown(previous.samePoint, currency, convert)).expenses;
  const leftOut = new Set([...spent.leftOut.keys(), ...loss.leftOut.keys()]);
  for (const [c, b] of [...current.breakdown, ...previous.samePoint]) {
    if (c !== currency && (await convert(b.total, c, currency)) == null) leftOut.add(c);
  }
  return {
    currency, income: combined.income, spent: spent.total, net: combined.total.minus(loss.total), lastSamePoint,
    change: spent.total.minus(lastSamePoint), changePercent: monthlyChangePercent(spent.total, lastSamePoint), leftOut: [...leftOut],
  };
}

/** The day before [date]: where last cycle's net worth is read for "this month". */
export const dayBefore = (date: LocalDate): LocalDate => plusDays(date, -1);

/** NetWorthCalculator.changePercent: whole percent, HALF_UP; null with nothing to compare with. */
export function netWorthChange(current: Dec, previous: Dec | undefined): number | null {
  if (!previous) return null;
  if (previous.isZero()) return current.isZero() ? 0 : null;
  return divideToScale(current.minus(previous).times(100), previous.abs(), 0, "HALF_UP").toNumber();
}
