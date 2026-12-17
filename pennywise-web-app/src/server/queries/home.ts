import "server-only";
import type { Avatar, Tone } from "@/core/icons";
import type { Cycle } from "@/core/cycle";
import { type Dec, ZERO } from "@/core/decimal";
import { type HomeFigures, type HomeInput, homeCycle, homeFigures, homePreviousCycle } from "@/core/home";
import { forTotals } from "@/core/ledger";
import { type NetWorthRange, type NetWorthTotal, netWorth, netWorthHistory } from "@/core/networth";
import { convertedEstimate, rateConverter } from "@/core/rates";
import { trackedRowsFilter } from "@/core/scope";
import { sortCurrencies } from "@/core/transactions";
import type { Db } from "../db";
import { type Base, type SearchParams, accountLabel, loadBase, param, profileParam, snapshot } from "./common";

export const RANGES = { "6m": "SIX_MONTHS", "1y": "ONE_YEAR", all: "ALL" } as const satisfies Record<string, NetWorthRange>;

export interface HomeView {
  base: Base;
  /** The currency the figures are in. */
  currency: string;
  currencies: string[];
  unified: boolean;
  profile: number | null;
  profiles: { id: number; name: string }[];
  range: keyof typeof RANGES;
  /** The trend has a point a day, not a month end each. */
  trendDaily: boolean;
  netWorth: {
    /** In [currency]: its own total, or every total converted (unified). */
    total: Dec | null;
    /** Native mode: the other currencies' totals, each on its own. */
    others: NetWorthTotal[];
    /** Unified mode: totals with no rate into [currency], not in [total]. */
    leftOut: Map<string, Dec>;
    detail: NetWorthTotal | null;
    countsLentBorrowed: boolean;
  };
  /** The trend in [currency]; empty when it has fewer than two points. */
  trend: { date: string; net: Dec }[];
  cycle: Cycle;
  figures: HomeFigures;
  accounts: { key: string; label: string; balance: string; currency: string; kind: "ASSETS" | "CARDS" | "LOANS"; avatar: Avatar }[];
  recent: { id: number; dateTime: string; merchant: string; category: string; type: string; amount: string; currency: string; partlyCounted: boolean; avatar: Avatar; tone: Tone; reimbursement: string | null }[];
}

/**
 * Home: net worth and its trend, this cycle's income, spent and net, the change from last
 * cycle at the same point, accounts and recent transactions, for one profile (or all) and in
 * one currency (or, unified, every currency converted into it with the stored rates).
 */
export async function homeView(db: Db, userId: string, sp: SearchParams = {}): Promise<HomeView | null> {
  const base = await loadBase(db, userId);
  if (!base) return null;
  const snap = await snapshot(db, base);
  const st = base.settings;
  const profile = profileParam(sp, st, snap.profiles);
  const u = param(sp, "unified");
  const unified = u === "1" ? true : u === "0" ? false : st.unified;
  const rangeKey = (Object.keys(RANGES).includes(param(sp, "range") ?? "") ? param(sp, "range") : "6m") as keyof typeof RANGES;

  const convert = rateConverter(snap.rates);

  const input: HomeInput = {
    transactions: snap.transactions, latestBalances: snap.latest, cards: snap.cards, loans: snap.loans, loanShares: snap.loanShares,
    ignored: st.ignored, profileId: profile, countCreditAsExpense: st.countCreditAsExpense, cycleStartDay: st.cycleStartDay, today: base.today,
  };
  const current = homeCycle(input);
  const previous = homePreviousCycle(input);
  const nwInput = { balances: snap.balances, ignored: st.ignored, profileId: profile, countLentBorrowed: st.countLentBorrowed, loans: snap.loans, transactions: snap.transactions };
  const nw = netWorth(nwInput);

  // The currency picker: what the figures hold; the app's choice of default.
  const currencies = sortCurrencies([...nw.totals.map((t) => t.currency), ...current.breakdown.keys(), ...current.forgiven.keys()]);
  const asked = param(sp, "cur")?.toUpperCase();
  const preferred = unified ? st.displayCurrency : st.baseCurrency;
  const currency = asked && (unified || currencies.includes(asked)) && /^[A-Z]{3}$/.test(asked) ? asked
    : unified || currencies.includes(preferred) ? preferred : currencies.includes("INR") ? "INR" : currencies[0] ?? preferred;

  const figures = await homeFigures(current, previous, currency, unified, convert);

  const nets = new Map(nw.totals.map((t) => [t.currency, t.net]));
  const estimate = unified ? await convertedEstimate(nets, currency, convert) : null;
  // Fewer than three month ends draw a bare line: show each day instead.
  let series = netWorthHistory(nwInput, RANGES[rangeKey], base.today);
  const daily = Math.max(0, ...series.map((x) => x.points.length)) < 3;
  if (daily) series = netWorthHistory(nwInput, RANGES[rangeKey], base.today, true);
  let trend: { date: string; net: Dec }[];
  if (unified) {
    const dates = [...new Set(series.flatMap((s) => s.points.map((p) => p.date)))].sort();
    trend = [];
    for (const date of dates) {
      const at = new Map<string, Dec>();
      for (const s of series) {
        const p = s.points.find((x) => x.date === date);
        if (p) at.set(s.currency, p.net);
      }
      trend.push({ date, net: (await convertedEstimate(at, currency, convert)).total });
    }
  } else {
    trend = (series.find((s) => s.currency === currency)?.points ?? []).map((p) => ({ date: p.date, net: p.net }));
  }

  const keep = trackedRowsFilter(profile, snap.latest, st.ignored, snap.cards);
  const recent = [];
  for (const t of snap.transactions) {
    if (recent.length === 8) break;
    if (!keep(t)) continue;
    const merchant = snap.aliasByMerchant.get(t.merchantName) ?? t.merchantName;
    recent.push({
      id: t.sourceId, dateTime: t.dateTime, merchant, category: t.category,
      type: t.transactionType, amount: t.amount, currency: t.currency, partlyCounted: forTotals(t) !== t, reimbursement: t.reimbursementStatus ?? null,
      avatar: snap.styles.transaction(merchant, t.category), tone: snap.styles.tone(t.category),
    });
  }

  return {
    base, currency, currencies, unified, profile, range: rangeKey, trendDaily: daily,
    profiles: snap.profiles.map((p) => ({ id: p.sourceId, name: p.name })),
    netWorth: {
      total: unified ? estimate!.total : nets.get(currency) ?? (nw.totals.length ? ZERO : null),
      others: unified ? [] : nw.totals.filter((t) => t.currency !== currency),
      leftOut: estimate?.leftOut ?? new Map(),
      detail: unified ? null : nw.totals.find((t) => t.currency === currency) ?? null,
      countsLentBorrowed: nw.countsLentBorrowed,
    },
    trend: trend.length >= 2 ? trend : [],
    cycle: current.cycle,
    figures,
    accounts: nw.accounts.map((a) => ({
      key: `${a.bankName}_${a.accountLast4}`, label: accountLabel(a), balance: a.balance, currency: a.currency,
      kind: (a.accountType ?? "").toUpperCase() === "LOAN" ? "LOANS" as const : a.isCreditCard ? "CARDS" as const : "ASSETS" as const,
      avatar: snap.styles.account(a.bankName),
    })),
    recent,
  };
}
