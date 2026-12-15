/**
 * A period against the ones before it, and where this one is heading.
 *
 * Ports (`app/src/main/java/com/pennywiseai/tracker/`):
 * - `presentation/analytics/AnalyticsViewModel.kt`: `periodNetSpend`, `periodChangePercent`,
 *   `PeriodChange.of`, `HISTORY_PERIODS` and the ranges of its history (budget cycles for a
 *   cycle, financial years for a financial year).
 * - `domain/spending/CycleAverages.kt`: `mean`.
 * - `domain/spending/SpendOutlook.kt`: `SpendForecast`.
 *
 * Every figure is in the view's one currency: the caller has filtered or converted to it.
 */
import { type TypeFilter, amountByCategory, analyticsRowsFor, netOf, refundNetting } from "./analytics";
import { type Cycle, previousCycle } from "./cycle";
import { type LocalDate, daysBetween, plusDays } from "./dates";
import { type Dec, ZERO, dec, divideToScale, sum } from "./decimal";
import type { TransactionRow, WithSplits } from "./rows";

/** The selected period and the five before it. */
export const HISTORY_PERIODS = 6;
export type PeriodKind = "CYCLE" | "FINANCIAL_YEAR";

/** One period's net total. [hasData] is false when no row counted in it: drawn as a stub, not a figure. */
export interface PeriodSpend { start: LocalDate; end: LocalDate; amount: Dec; hasData: boolean }

/** The selected period against the one before it; [toDate] when it is still running, so both stop at the same day. */
export interface PeriodChange { previous: PeriodSpend; percent: Dec; isUp: boolean; toDate: boolean }

/** [periods] run oldest first and end with the selected one. */
export interface PeriodHistory { kind: PeriodKind; periods: PeriodSpend[]; change: PeriodChange | null }

/** The periods before [window], the latest first. */
export function previousPeriods(kind: PeriodKind, window: Cycle, startDay: number): Cycle[] {
  const out: Cycle[] = [];
  let last = window;
  while (out.length < HISTORY_PERIODS - 1) {
    last = kind === "CYCLE" ? previousCycle(last, startDay)
      // A financial year starts on 1 April, so a year back is the same day.
      : [`${String(Number(last[0].slice(0, 4)) - 1).padStart(4, "0")}${last[0].slice(4)}`, plusDays(last[0], -1)];
    out.push(last);
  }
  return out;
}

/** periodNetSpend: a view's net total over [rows] (already scoped), and whether any row counted in it. */
export async function periodNetSpend(
  rows: readonly WithSplits[],
  filter: TypeFilter,
  categoryFilter: ReadonlySet<string> | null,
  parentOf: ReadonlyMap<string, string>,
  amountOf: (tx: TransactionRow) => Promise<Dec | null> | Dec | null,
): Promise<{ total: Dec; hasVisibleRows: boolean }> {
  let gross: Dec | null = null;
  for (const row of analyticsRowsFor(rows, filter)) {
    if (categoryFilter != null && ![...amountByCategory(row).keys()].some((k) => categoryFilter.has(k || "Others"))) continue;
    const amount = await amountOf(row.transaction);
    if (amount == null) continue; // No rate for it: left out, never at face value.
    gross = (gross ?? ZERO).plus(amount);
  }
  const refunds = await refundNetting(rows, filter, categoryFilter, parentOf, amountOf);
  return { total: netOf(gross ?? ZERO, refunds.total), hasVisibleRows: gross != null };
}

/** periodChangePercent: the whole-number size of a change from [base]; null with nothing to compare with. */
export const periodChangePercent = (current: Dec, base: Dec): Dec | null =>
  (base.greaterThan(0) ? divideToScale(current.minus(base).abs().times(dec("100")), base, 0, "HALF_UP") : null);

/** PeriodChange.of. */
export function periodChange(current: Dec, base: Dec, previous: PeriodSpend, toDate: boolean): PeriodChange | null {
  const percent = periodChangePercent(current, base);
  return percent && { previous, percent, isUp: current.greaterThan(base), toDate };
}

/** The day a period is named after: a 25 Oct – 24 Nov cycle is November. */
export const midpoint = (p: { start: LocalDate; end: LocalDate }): LocalDate => plusDays(p.start, Math.floor(daysBetween(p.start, p.end) / 2));

/** CycleAverages.CYCLES. */
export const USUAL_PERIODS = 3;

/** CycleAverages.mean: the last three periods' average, or null unless all three have data. */
export function usualSpend(previous: readonly (Dec | null)[]): Dec | null {
  const history = previous.slice(0, USUAL_PERIODS);
  if (history.length < USUAL_PERIODS || history.some((v) => v == null)) return null;
  return divideToScale(sum(history as Dec[]), dec(String(USUAL_PERIODS)), 0, "HALF_UP");
}

/** Before this many days the pace is noise: one rent payment on day 2 would set it. */
export const FORECAST_MIN_DAYS = 7;

export interface SpendForecast {
  /** Spent so far ÷ days elapsed (today counts) × days in the period. */
  projected: Dec;
  periodEnd: LocalDate;
  daysLeft: number;
  usual: Dec | null;
  /** How far [projected] is above [usual]; null when it isn't. */
  overUsual: Dec | null;
  /** The daily spend for the days left that lands on [usual]; null when it is already passed. */
  dailyToStayAtUsual: Dec | null;
}

/** SpendForecast.of. [previous] is the spend of the periods before, the latest first; null for one with no data. */
export function spendForecast(spent: Dec, [start, end]: Cycle, today: LocalDate, previous: readonly (Dec | null)[]): SpendForecast | null {
  if (today < start || today > end) return null;
  const elapsed = daysBetween(start, today) + 1;
  if (elapsed < FORECAST_MIN_DAYS) return null;
  const total = daysBetween(start, end) + 1;
  const daysLeft = total - elapsed;
  const projected = divideToScale(spent.times(total), dec(String(elapsed)), 0, "HALF_UP");
  const usual = usualSpend(previous);
  const overUsual = usual && projected.greaterThan(usual) ? projected.minus(usual) : null;
  return {
    projected, periodEnd: end, daysLeft, usual, overUsual,
    dailyToStayAtUsual: usual && overUsual && daysLeft > 0 && spent.lessThan(usual) ? divideToScale(usual.minus(spent), dec(String(daysLeft)), 0, "DOWN") : null,
  };
}
