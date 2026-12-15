import "server-only";
import {
  type AnalyticsSummary, type TrendBucket, type TrendPoint, type TypeFilter, TYPE_FILTERS, analyticsSummary, defaultTypeFilter, expandWithChildren, netsRefunds, parentNameOf, spendingTrend,
} from "@/core/analytics";
import { currentCycle, previousCycle } from "@/core/cycle";
import { type LocalDate, atDay, daysBetween, plusDays, plusMonths, yearMonthOf } from "@/core/dates";
import { type Dec, ZERO, dec } from "@/core/decimal";
import type { Avatar } from "@/core/icons";
import { type PeriodHistory, type PeriodKind, type SpendForecast, periodChange, periodNetSpend, previousPeriods, spendForecast } from "@/core/periods";
import { rateConverter } from "@/core/rates";
import type { TransactionRow } from "@/core/rows";
import { analyticsScope, withSplits } from "@/core/scope";
import { sortCurrencies } from "@/core/transactions";
import type { Db } from "../db";
import { type Base, type LiveTx, type SearchParams, dateParam, inWindow, loadBase, param, profileParam, snapshot } from "./common";
import { financialYearStart } from "./transactions";

export const PERIODS = { cycle: "This cycle", last: "Last cycle", fy: "This FY", "3m": "3 months", "6m": "6 months", "12m": "12 months", custom: "Custom" } as const;
export type Period = keyof typeof PERIODS;

/** The days a period covers, both included. Months count back from the start of this month. */
export function periodWindow(period: Period, today: LocalDate, startDay: number, from: LocalDate | null, to: LocalDate | null): [LocalDate, LocalDate] {
  const cycle = currentCycle(today, startDay);
  switch (period) {
    case "cycle": return [cycle[0], cycle[1]];
    case "last": return [...previousCycle(cycle, startDay)];
    case "fy": return [financialYearStart(today), today];
    case "3m": case "6m": case "12m": {
      const months = Number(period.slice(0, -1));
      return [atDay(plusMonths(yearMonthOf(today), -(months - 1)), 1), today];
    }
    case "custom": return from && to && from <= to ? [from, to] : [cycle[0], cycle[1]];
  }
}

export interface AnalyticsView {
  base: Base;
  period: Period;
  window: [LocalDate, LocalDate];
  type: TypeFilter;
  currency: string;
  currencies: string[];
  unified: boolean;
  profile: number | null;
  profiles: { id: number; name: string }[];
  category: string | null;
  summary: AnalyticsSummary;
  /** Category name → its avatar on the phone (its picture and colour). */
  categoryAvatars: Record<string, Avatar>;
  /** Merchant name → its avatar (a logo, else initials). */
  merchantAvatars: Record<string, Avatar>;
  bucket: TrendBucket;
  trend: TrendPoint[];
  /** Every day of the window, for the heatmap. */
  days: TrendPoint[];
  /** Unified mode: currencies in the window with no rate into [currency], left out. */
  leftOut: string[];
  /** The period against the five before it, for a cycle or the financial year; the others have none before them. */
  history: PeriodHistory | null;
  /** Where this cycle is heading, in a spend view. */
  forecast: SpendForecast | null;
}

/**
 * Analytics: the window's rows, scoped as AnalyticsViewModel scopes them (profile, ignored
 * accounts as stored), of one currency or all converted, through [analyticsSummary]; the
 * trend and heatmap from the same rows with [spendingTrend].
 */
export async function analyticsView(db: Db, userId: string, sp: SearchParams = {}): Promise<AnalyticsView | null> {
  const base = await loadBase(db, userId);
  if (!base) return null;
  const snap = await snapshot(db, base);
  const st = base.settings;
  const period = (Object.keys(PERIODS).includes(param(sp, "period") ?? "") ? param(sp, "period") : "cycle") as Period;
  const window = periodWindow(period, base.today, st.cycleStartDay, dateParam(param(sp, "from")), dateParam(param(sp, "to")));
  const askedType = (param(sp, "type") ?? "").toUpperCase() as TypeFilter;
  const type = TYPE_FILTERS.includes(askedType) ? askedType : defaultTypeFilter(st.countCreditAsExpense);
  const profile = profileParam(sp, st, snap.profiles);
  const u = param(sp, "unified");
  const unified = u === "1" ? true : u === "0" ? false : st.unified;
  const convert = rateConverter(snap.rates);

  // Ties newest id first, as the app's date_time index returns them (core/scope.ts, between).
  const newestFirst = (rows: LiveTx[]) => rows.sort((a, b) => (a.at < b.at ? 1 : a.at > b.at ? -1 : b.sourceId - a.sourceId));
  const inRange = newestFirst(inWindow(snap.transactions, window[0], window[1]));
  const currencies = sortCurrencies(inRange.map((t) => t.currency));
  const asked = param(sp, "cur")?.toUpperCase();
  const currency = unified
    ? asked && /^[A-Z]{3}$/.test(asked) ? asked : st.displayCurrency
    : asked && currencies.includes(asked) ? asked : currencies.includes(st.baseCurrency) ? st.baseCurrency : currencies[0] ?? st.baseCurrency;

  const inScope = (rows: LiveTx[]) => analyticsScope(withSplits(unified ? rows : rows.filter((t) => t.currency === currency), snap.splits), profile, snap.latest, st.ignored);
  const scoped = inScope(inRange);
  const category = param(sp, "category")?.trim() || null;
  const amountOf = (tx: { currency: string }, amount: Dec) => convert(amount, tx.currency, currency);
  const summary = await analyticsSummary({ scoped, filter: type, categoryFilter: category, categories: snap.categories, amountOf, unified });

  const span = daysBetween(window[0], window[1]);
  const bucket: TrendBucket = span <= 62 ? "DAY" : span <= 3 * 366 ? "MONTH" : "YEAR";
  const trendArgs = { rows: summary.rows, refundsByDay: summary.refundsByDay, start: window[0], end: window[1], today: base.today };
  const rowAmount = (tx: { currency: string; amount: string }) => (unified ? convert(dec(tx.amount), tx.currency, currency) : dec(tx.amount));
  const trend = await spendingTrend({ ...trendArgs, bucket, amountOf: rowAmount });
  const days = bucket === "DAY" ? trend : await spendingTrend({ ...trendArgs, bucket: "DAY", amountOf: rowAmount });

  // This view's total over the periods before, and over this one up to today: AnalyticsViewModel's periodHistory.
  const kind: PeriodKind | null = period === "cycle" || period === "last" ? "CYCLE" : period === "fy" ? "FINANCIAL_YEAR" : null;
  const categorySet = category == null ? null : expandWithChildren(snap.categories, [category]);
  const parentOf = categorySet == null ? parentNameOf(snap.categories) : new Map<string, string>();
  const spendOf = async (rows: ReturnType<typeof inScope>) =>
    (rows.length === 0 ? null : periodNetSpend(rows, type, categorySet, parentOf, (tx: TransactionRow) => rowAmount(tx)));
  const spendIn = ([from, to]: readonly [LocalDate, LocalDate]) => spendOf(inScope(newestFirst(inWindow(snap.transactions, from, to))));
  let history: PeriodHistory | null = null;
  let forecast: SpendForecast | null = null;
  if (kind) {
    const before = previousPeriods(kind, window, st.cycleStartDay);
    const spends = await Promise.all(before.map(spendIn));
    const running = window[0] <= base.today && base.today <= window[1];
    // Rows dated after today are in the cycle's total, but not in its pace.
    const soFar = running ? (await spendOf(scoped.filter((r) => r.transaction.at.slice(0, 10) <= base.today)))?.total ?? ZERO : summary.total;
    const bars = before.map(([start, end], i) => ({ start, end, amount: spends[i]?.total ?? ZERO, hasData: spends[i]?.hasVisibleRows === true }));
    const [last] = before;
    // A running period is compared with the same days of the one before, not with all of it.
    const sameDay = plusDays(last![0], daysBetween(window[0], base.today));
    const compared = running ? (await spendIn([last![0], sameDay < last![1] ? sameDay : last![1]]))?.total ?? ZERO : spends[0]?.total ?? ZERO;
    history = {
      kind,
      periods: [...bars.reverse(), { start: window[0], end: window[1], amount: summary.total, hasData: summary.transactionCount > 0 }],
      change: spends[0] ? periodChange(soFar, compared, bars.at(-1)!, running) : null,
    };
    if (period === "cycle" && netsRefunds(type)) forecast = spendForecast(soFar, window, base.today, spends.map((s) => s?.total ?? null));
  }

  const leftOut = unified ? currencies.filter((c) => c.toUpperCase() !== currency && convert(dec("1"), c, currency) == null) : [];

  return {
    base, period, window, type, currency, currencies, unified, profile, category, summary, bucket, trend, days, leftOut, history, forecast,
    profiles: snap.profiles.map((p) => ({ id: p.sourceId, name: p.name })),
    categoryAvatars: Object.fromEntries(summary.categories.map((c) => [c.name, snap.styles.category(c.name)])),
    merchantAvatars: Object.fromEntries(summary.merchants.map((m) => [m.name, snap.styles.transaction(m.name, null)])),
  };
}

