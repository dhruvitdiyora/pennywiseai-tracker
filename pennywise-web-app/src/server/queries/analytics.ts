import "server-only";
import {
  type AnalyticsSummary, type TrendBucket, type TrendPoint, type TypeFilter, TYPE_FILTERS, analyticsSummary, defaultTypeFilter, spendingTrend,
} from "@/core/analytics";
import { currentCycle, previousCycle } from "@/core/cycle";
import { type LocalDate, atDay, daysBetween, plusMonths, yearMonthOf } from "@/core/dates";
import { type Dec, dec } from "@/core/decimal";
import type { Avatar } from "@/core/icons";
import { rateConverter } from "@/core/rates";
import { analyticsScope, withSplits } from "@/core/scope";
import { sortCurrencies } from "@/core/transactions";
import type { Db } from "../db";
import { type Base, type SearchParams, dateParam, inWindow, loadBase, param, profileParam, snapshot } from "./common";

export const PERIODS = { cycle: "This cycle", last: "Last cycle", "3m": "3 months", "6m": "6 months", "12m": "12 months", custom: "Custom" } as const;
export type Period = keyof typeof PERIODS;

/** The days a period covers, both included. Months count back from the start of this month. */
export function periodWindow(period: Period, today: LocalDate, startDay: number, from: LocalDate | null, to: LocalDate | null): [LocalDate, LocalDate] {
  const cycle = currentCycle(today, startDay);
  switch (period) {
    case "cycle": return [cycle[0], cycle[1]];
    case "last": return [...previousCycle(cycle, startDay)];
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
  const inRange = inWindow(snap.transactions, window[0], window[1])
    .sort((a, b) => (a.at < b.at ? 1 : a.at > b.at ? -1 : b.sourceId - a.sourceId));
  const currencies = sortCurrencies(inRange.map((t) => t.currency));
  const asked = param(sp, "cur")?.toUpperCase();
  const currency = unified
    ? asked && /^[A-Z]{3}$/.test(asked) ? asked : st.displayCurrency
    : asked && currencies.includes(asked) ? asked : currencies.includes(st.baseCurrency) ? st.baseCurrency : currencies[0] ?? st.baseCurrency;

  const loaded = withSplits(unified ? inRange : inRange.filter((t) => t.currency === currency), snap.splits);
  const scoped = analyticsScope(loaded, profile, snap.latest, st.ignored);
  const category = param(sp, "category")?.trim() || null;
  const amountOf = (tx: { currency: string }, amount: Dec) => convert(amount, tx.currency, currency);
  const summary = await analyticsSummary({ scoped, filter: type, categoryFilter: category, categories: snap.categories, amountOf, unified });

  const span = daysBetween(window[0], window[1]);
  const bucket: TrendBucket = span <= 62 ? "DAY" : span <= 3 * 366 ? "MONTH" : "YEAR";
  const trendArgs = { rows: summary.rows, refundsByDay: summary.refundsByDay, start: window[0], end: window[1], today: base.today };
  const rowAmount = (tx: { currency: string; amount: string }) => (unified ? convert(dec(tx.amount), tx.currency, currency) : dec(tx.amount));
  const trend = await spendingTrend({ ...trendArgs, bucket, amountOf: rowAmount });
  const days = bucket === "DAY" ? trend : await spendingTrend({ ...trendArgs, bucket: "DAY", amountOf: rowAmount });

  const leftOut = unified ? currencies.filter((c) => c.toUpperCase() !== currency && convert(dec("1"), c, currency) == null) : [];

  return {
    base, period, window, type, currency, currencies, unified, profile, category, summary, bucket, trend, days, leftOut,
    profiles: snap.profiles.map((p) => ({ id: p.sourceId, name: p.name })),
    categoryAvatars: Object.fromEntries(summary.categories.map((c) => [c.name, snap.styles.category(c.name)])),
    merchantAvatars: Object.fromEntries(summary.merchants.map((m) => [m.name, snap.styles.transaction(m.name, null)])),
  };
}

