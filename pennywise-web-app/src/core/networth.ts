/**
 * Net worth per currency, its trend, and money lent and borrowed.
 *
 * Ports (`app/src/main/java/com/pennywiseai/tracker/`):
 * - `domain/spending/NetWorth.kt`: `netWorthGroup`, `NetWorth.totals`, `NetWorth.lentBorrowed`.
 * - `domain/spending/NetWorthLoader.kt`: the scoping inside `observe()` (ignored accounts,
 *   profile, one row per account, the account's resolved currency), `netWorthSnapshot`, and
 *   `observeHistory` (the trend's rows, earliest date and points), as plain functions.
 * - `domain/spending/NetWorthHistory.kt`: `points`, `series`.
 * - The queries they read: `AccountBalanceDao.getAllLatestBalances` ([latestBalances]) and
 *   `getBalanceTrendRows` ([balanceTrendRows]); `LoanDao.getActiveLoans`.
 * - `data/ledger/ManualBalanceHistory.kt` and `ManualBalanceSum.kt`: the past of an account
 *   kept by hand ([manualBalanceHistory], [signedMove]).
 * Currencies are never added together: one total, and one series, per currency.
 */
import {
  type LocalDate, type LocalDateTime, atDay, atEndOfMonth, endOfDay, localDateTime, plusDays, plusMonths, startOfDay, toLocalDate, yearMonthOf,
} from "./dates";
import { type Dec, ZERO, dec } from "./decimal";
import { resolveAccountCurrency } from "./format";
import { isPairedTransferLeg, ledgerType } from "./ledger";
import type { BalanceRow, LoanRow, TransactionRow } from "./rows";
import { isIgnored, keyFor } from "./scope";

export type NetWorthGroup = "ASSETS" | "CARDS" | "LOANS";

/** AccountBalanceEntity.isLoan: a bank loan account. */
export const isLoanAccount = (a: BalanceRow) => (a.accountType ?? "").toUpperCase() === "LOAN" && a.accountType != null;

/** netWorthGroup: a loan account or a card is owed and taken off; the rest is held. */
export const netWorthGroup = (a: BalanceRow): NetWorthGroup => (isLoanAccount(a) ? "LOANS" : a.isCreditCard ? "CARDS" : "ASSETS");

/** AccountBalanceEntity.countsInNetWorth. */
export const countsInNetWorth = (a: BalanceRow) => a.includeInNetWorth && !a.isArchived;

export interface NetWorthTotal {
  currency: string;
  assets: Dec;
  cards: Dec;
  loans: Dec;
  receivables: Dec;
  payables: Dec;
  /** assets − cards − loans + receivables − payables */
  net: Dec;
}

export interface LentBorrowed {
  lent: Map<string, Dec>;
  borrowed: Map<string, Dec>;
}

export const NO_LENT_BORROWED: LentBorrowed = { lent: new Map(), borrowed: new Map() };

const groupBy = <T, K>(items: readonly T[], key: (t: T) => K): Map<K, T[]> => {
  const out = new Map<K, T[]>();
  for (const it of items) {
    const k = key(it);
    const list = out.get(k);
    if (list) list.push(it);
    else out.set(k, [it]);
  }
  return out;
};

const sumGroup = (rows: readonly BalanceRow[], group: NetWorthGroup) =>
  rows.filter((r) => netWorthGroup(r) === group).reduce((t, r) => t.plus(dec(r.balance)), ZERO);

/**
 * NetWorth.totals: one total per currency, the currency with most accounts first (ties in
 * first-seen order). With [lentBorrowed], lent money adds and borrowed money takes off in
 * its own currency, and a currency held only in loans to people gets its own total.
 */
export function netWorthTotals(accounts: readonly BalanceRow[], lentBorrowed: LentBorrowed = NO_LENT_BORROWED): NetWorthTotal[] {
  const byCurrency = groupBy(accounts, (a) => a.currency);
  const currencies = new Set([...byCurrency.keys(), ...lentBorrowed.lent.keys(), ...lentBorrowed.borrowed.keys()]);
  const totals = [...currencies].map((currency) => {
    const held = byCurrency.get(currency) ?? [];
    const assets = sumGroup(held, "ASSETS"), cards = sumGroup(held, "CARDS"), loans = sumGroup(held, "LOANS");
    const receivables = lentBorrowed.lent.get(currency) ?? ZERO;
    const payables = lentBorrowed.borrowed.get(currency) ?? ZERO;
    return { currency, assets, cards, loans, receivables, payables, net: assets.minus(cards).minus(loans).plus(receivables).minus(payables) };
  });
  const count = (c: string) => accounts.filter((a) => a.currency === c).length;
  return totals.map((t, i) => [t, i] as const).sort((a, b) => count(b[0].currency) - count(a[0].currency) || a[1] - b[1]).map(([t]) => t);
}

/** NetWorth.lentBorrowed: each active loan's open balance, per (upper-cased) currency and direction. */
export function lentBorrowed(loans: readonly LoanRow[]): LentBorrowed {
  const open = loans.filter((l) => l.status === "ACTIVE" && dec(l.remainingAmount).greaterThan(0));
  const total = (direction: string) => {
    const out = new Map<string, Dec>();
    for (const l of open.filter((it) => it.direction === direction)) {
      const c = l.currency.toUpperCase();
      out.set(c, (out.get(c) ?? ZERO).plus(dec(l.remainingAmount)));
    }
    return out;
  };
  return { lent: total("LENT"), borrowed: total("BORROWED") };
}

/**
 * AccountBalanceDao.getAllLatestBalances: each account's row(s) at its newest timestamp,
 * ordered as SQLite orders the stored text balance, descending.
 */
export function latestBalances<T extends BalanceRow>(rows: readonly T[]): T[] {
  const newest = new Map<string, LocalDateTime>();
  for (const r of rows) {
    const key = `${r.bankName}\u0000${r.accountLast4}`;
    const at = localDateTime(r.timestamp);
    if (!newest.has(key) || at > newest.get(key)!) newest.set(key, at);
  }
  return rows
    .filter((r) => localDateTime(r.timestamp) === newest.get(`${r.bankName}\u0000${r.accountLast4}`))
    .map((r, i) => [r, i] as const)
    .sort((a, b) => (a[0].balance < b[0].balance ? 1 : a[0].balance > b[0].balance ? -1 : a[1] - b[1]))
    .map(([r]) => r);
}

export interface NetWorthSnapshot<T extends BalanceRow = BalanceRow> {
  /** The accounts counted, each with its resolved currency. */
  accounts: T[];
  totals: NetWorthTotal[];
  /** Left out of net worth by the user: listed, in no total. */
  notCounted: T[];
  countsLentBorrowed: boolean;
}

/** netWorthSnapshot: archived accounts are in neither list. */
export function netWorthSnapshot<T extends BalanceRow>(accounts: readonly T[], lb: LentBorrowed | null): NetWorthSnapshot<T> {
  const open = accounts.filter((a) => !a.isArchived);
  return {
    accounts: open.filter(countsInNetWorth),
    totals: netWorthTotals(open.filter(countsInNetWorth), lb ?? NO_LENT_BORROWED),
    notCounted: open.filter((a) => !countsInNetWorth(a)),
    countsLentBorrowed: lb != null,
  };
}

export interface NetWorthInput<T extends BalanceRow> {
  /** Every balance row (the snapshot history). */
  balances: readonly T[];
  /** The ignored accounts' keys, as stored (no linked cards). */
  ignored: Iterable<string>;
  /** null = all profiles. */
  profileId: number | null;
  countLentBorrowed: boolean;
  /** Every loan; the active ones count. */
  loans: readonly LoanRow[];
}

export interface NetWorthHistoryInput<T extends BalanceRow> extends NetWorthInput<T> {
  /** Every transaction: the past balances of accounts kept by hand are worked out from them. */
  transactions: readonly TransactionRow[];
}

/** The accounts NetWorthLoader.observe() counts from: in scope, one row per account, currency resolved. */
export function netWorthAccounts<T extends BalanceRow>(balances: readonly T[], ignored: Iterable<string>, profileId: number | null): T[] {
  const keys = new Set(ignored);
  const seen = new Set<string>();
  return latestBalances(balances)
    .filter((b) => !isIgnored(keys, b.bankName, b.accountLast4) && (profileId == null || b.profileId === profileId))
    .map((b, i) => [b, i] as const)
    .sort((a, b) => b[0].sourceId - a[0].sourceId || a[1] - b[1])
    .map(([b]) => b)
    .filter((b) => {
      const key = keyFor(b.bankName, b.accountLast4);
      if (seen.has(key)) return false;
      seen.add(key);
      return true;
    })
    .map((b) => ({ ...b, currency: resolveAccountCurrency(b.sourceType, b.currency, b.bankName) }));
}

/** NetWorthLoader.observe(): today's net worth in scope. */
export function netWorth<T extends BalanceRow>(input: NetWorthInput<T>): NetWorthSnapshot<T> {
  const accounts = netWorthAccounts(input.balances, input.ignored, input.profileId);
  const active = input.loans.filter((l) => l.status === "ACTIVE");
  return netWorthSnapshot(accounts, input.countLentBorrowed ? lentBorrowed(active) : null);
}

// ── The trend ────────────────────────────────────────────────────────────────

/** NetWorthRange: how far back the trend reaches, in months (null = all). */
export const NET_WORTH_RANGES = { SIX_MONTHS: 6, ONE_YEAR: 12, ALL: null } as const;
export type NetWorthRange = keyof typeof NET_WORTH_RANGES;

export interface NetWorthPoint { date: LocalDate; assets: Dec; cards: Dec; loans: Dec; net: Dec }
export interface NetWorthSeries { currency: string; points: NetWorthPoint[] }

/**
 * NetWorthHistory.points: each month end from the range's first month that's before
 * [today], then today; one point a day from [earliest] when that gives fewer than two
 * points on or after it.
 */
export function trendPoints(range: NetWorthRange, today: LocalDate, earliest: LocalDate | null): LocalDate[] {
  const months = NET_WORTH_RANGES[range];
  const firstMonth = months == null ? yearMonthOf(earliest ?? today) : plusMonths(yearMonthOf(today), -months);
  const monthly: LocalDate[] = [];
  for (let ym = firstMonth; atEndOfMonth(ym) < today; ym = plusMonths(ym, 1)) monthly.push(atEndOfMonth(ym));
  monthly.push(today);
  if (earliest == null || !(earliest < today)) return monthly;
  if (monthly.filter((d) => d >= earliest).length >= 2) return monthly;
  const daily: LocalDate[] = [];
  for (let d = earliest; d <= today; d = plusDays(d, 1)) daily.push(d);
  return daily;
}

/**
 * NetWorthHistory.series: per currency of [accounts] (NetWorth.totals' order), at each point
 * each account's latest row in [snapshots] up to that day's end (today: its current balance),
 * grouped by the account's group today. A point where no account has a row is left out.
 */
export function trendSeries(accounts: readonly BalanceRow[], snapshots: readonly BalanceRow[], points: readonly LocalDate[], today: LocalDate): NetWorthSeries[] {
  const key = (b: BalanceRow) => `${b.bankName}\u0000${b.accountLast4}`;
  const accountKeys = new Set(accounts.map(key));
  const history = new Map<string, BalanceRow[]>();
  for (const s of snapshots) {
    if (!accountKeys.has(key(s))) continue;
    const list = history.get(key(s)) ?? [];
    list.push(s);
    history.set(key(s), list);
  }
  for (const list of history.values()) {
    list.sort((a, b) => {
      const ta = localDateTime(a.timestamp), tb = localDateTime(b.timestamp);
      return ta < tb ? -1 : ta > tb ? 1 : a.sourceId - b.sourceId;
    });
  }
  return netWorthTotals(accounts).map(({ currency }) => {
    const inCurrency = accounts.filter((a) => a.currency === currency);
    const series: NetWorthPoint[] = [];
    for (const date of points) {
      const balances: [NetWorthGroup, Dec][] = [];
      for (const account of inCurrency) {
        let balance: string | undefined;
        if (!(date < today)) balance = account.balance;
        else {
          const end = endOfDay(date);
          balance = history.get(key(account))?.findLast((r) => localDateTime(r.timestamp) <= end)?.balance;
        }
        if (balance != null) balances.push([netWorthGroup(account), dec(balance)]);
      }
      if (balances.length === 0) continue;
      const sum = (g: NetWorthGroup) => balances.filter(([group]) => group === g).reduce((t, [, v]) => t.plus(v), ZERO);
      const assets = sum("ASSETS"), cards = sum("CARDS"), loans = sum("LOANS");
      series.push({ date, assets, cards, loans, net: assets.minus(cards).minus(loans) });
    }
    return { currency, points: series };
  });
}

/**
 * AccountBalanceDao.getBalanceTrendRows: every row from [start] to [end], plus each account's
 * row(s) at its last timestamp before [start]; oldest first.
 */
export function balanceTrendRows<T extends BalanceRow>(rows: readonly T[], start: LocalDateTime, end: LocalDateTime): T[] {
  const lastBefore = new Map<string, LocalDateTime>();
  for (const r of rows) {
    const at = localDateTime(r.timestamp);
    const k = `${r.bankName}\u0000${r.accountLast4}`;
    if (at < start && (!lastBefore.has(k) || at > lastBefore.get(k)!)) lastBefore.set(k, at);
  }
  return rows
    .map((r, i) => [r, localDateTime(r.timestamp), i] as const)
    .filter(([r, at]) => (at >= start && at <= end) || at === lastBefore.get(`${r.bankName}\u0000${r.accountLast4}`))
    .sort((a, b) => (a[1] < b[1] ? -1 : a[1] > b[1] ? 1 : a[2] - b[2]))
    .map(([r]) => r);
}

/** signedAccountSum, for one transaction: what it does to [account]'s balance, money in +, money out −. */
export function signedMove(tx: TransactionRow, account: BalanceRow): Dec {
  if (tx.isDeleted || tx.currency !== account.currency) return ZERO;
  const { bankName: bank, accountLast4: last4 } = account;
  const own = tx.bankName === bank && tx.accountNumber === last4;
  const amount = dec(tx.amount);
  if (tx.transactionType !== "TRANSFER") return !own ? ZERO : tx.transactionType === "INCOME" ? amount : ZERO.minus(amount);
  if (tx.fromAccount !== last4 && tx.toAccount !== last4) return ZERO;
  if (isPairedTransferLeg(tx)) {
    const type = own ? ledgerType(tx) : null;
    return type === "INCOME" ? amount : type === "EXPENSE" ? ZERO.minus(amount) : ZERO;
  }
  let sum = ZERO;
  if (tx.toAccount === last4 && (tx.toBankName == null || tx.toBankName === bank)) sum = sum.plus(amount);
  if (tx.fromAccount === last4 && (tx.fromBankName == null || tx.fromBankName === bank)) sum = sum.minus(amount);
  return sum;
}

/**
 * AccountBalanceRepository.getBalanceTrendRows: an account kept by hand stores its OPENING row (the
 * balance before all its transactions) and one MANUAL row that moves to now on every change, so each
 * row of it is carried forward with the account's transactions up to the next. [balances] is every
 * stored row, [rows] the window's. The newest row stays as stored; one row before [start] is kept.
 */
export function manualBalanceHistory<T extends BalanceRow>(
  rows: readonly T[], balances: readonly T[], transactions: readonly TransactionRow[], start: LocalDateTime,
): T[] {
  const key = (b: BalanceRow) => `${b.bankName}\u0000${b.accountLast4}`;
  const openings = new Map<string, T>();
  for (const b of balances) {
    if (b.sourceType !== "OPENING" || b.isCreditCard || isLoanAccount(b)) continue;
    const held = openings.get(key(b));
    if (!held || localDateTime(b.timestamp) < localDateTime(held.timestamp)) openings.set(key(b), b);
  }
  if (openings.size === 0) return [...rows];
  const out: T[] = [];
  for (const [account, own] of groupBy(rows, key)) {
    const opening = openings.get(account);
    if (!opening) {
      out.push(...own);
      continue;
    }
    const moves = transactions
      .map((t) => ({ at: localDateTime(t.dateTime), amount: signedMove(t, opening) }))
      .filter((m) => !m.amount.isZero())
      .sort((a, b) => (a.at < b.at ? -1 : a.at > b.at ? 1 : 0));
    const stored = [...own].sort((a, b) => {
      const ta = localDateTime(a.timestamp), tb = localDateTime(b.timestamp);
      return ta < tb ? -1 : ta > tb ? 1 : a.sourceId - b.sourceId;
    });
    const history = stored.flatMap((row, i) => {
      const next = stored[i + 1];
      if (!next) return [row];
      const at = localDateTime(row.timestamp), until = localDateTime(next.timestamp);
      let held = dec(row.balance);
      if (row.sourceType === "OPENING") for (const m of moves) if (m.at <= at) held = held.plus(m.amount);
      const carried = [{ ...row, balance: held.toFixed() }];
      for (const m of moves) {
        if (m.at <= at || m.at >= until) continue;
        held = held.plus(m.amount);
        carried.push({ ...row, balance: held.toFixed(), timestamp: m.at });
      }
      return carried;
    });
    const before = history.findLast((r) => localDateTime(r.timestamp) < start);
    if (before) out.push(before);
    out.push(...history.filter((r) => localDateTime(r.timestamp) >= start));
  }
  return out;
}

/** NetWorthLoader.observeHistory: the trend of the accounts [netWorth] counts; its last point is today's figure. */
export function netWorthHistory<T extends BalanceRow>(input: NetWorthHistoryInput<T>, range: NetWorthRange, today: LocalDate, daily = false): NetWorthSeries[] {
  const snapshot = netWorth(input);
  const months = NET_WORTH_RANGES[range];
  const start = months == null ? "1970-01-01T00:00:00.000000" : startOfDay(atDay(plusMonths(yearMonthOf(today), -months), 1));
  const rows = manualBalanceHistory(balanceTrendRows(input.balances, start, endOfDay(today)), input.balances, input.transactions, start);
  const keys = new Set(snapshot.accounts.map((a) => keyFor(a.bankName, a.accountLast4)));
  let earliest: LocalDateTime | null = null;
  for (const r of rows) {
    if (!keys.has(keyFor(r.bankName, r.accountLast4))) continue;
    const at = localDateTime(r.timestamp);
    if (earliest == null || at < earliest) earliest = at;
  }
  const first = earliest == null ? null : toLocalDate(earliest);
  // [daily]: one point a day from the first row in the range, as Home's balance trend
  // draws a short history (BalanceTrend.kt), rather than two or three month ends.
  const points = daily ? dailyPoints(first ?? today, start.slice(0, 10), today) : trendPoints(range, today, first);
  return trendSeries(snapshot.accounts, rows, points, today);
}

function dailyPoints(first: LocalDate, rangeStart: LocalDate, today: LocalDate): LocalDate[] {
  const days: LocalDate[] = [];
  for (let d = first > rangeStart ? first : rangeStart; d <= today; d = plusDays(d, 1)) days.push(d);
  return days;
}
