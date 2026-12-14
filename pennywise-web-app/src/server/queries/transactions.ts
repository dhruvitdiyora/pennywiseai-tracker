import "server-only";
import type { Avatar, Tone } from "@/core/icons";
import { and, eq } from "drizzle-orm";
import { type TypeFilter, TYPE_FILTERS, parentNameOf } from "@/core/analytics";
import { type Dec, dec } from "@/core/decimal";
import { forTotals, withSplitsForTotals } from "@/core/ledger";
import { currentCycle, previousCycle } from "@/core/cycle";
import type { LocalDate } from "@/core/dates";
import { trackedRowsFilter } from "@/core/scope";
import {
  CategorySplitShares, type CurrencyGroupedTotals, currencyGroupedTotals, filterableCategories, filterByAccount, filterByCategories,
  filterBySearch, filterByTag, filterByType, sortCurrencies,
} from "@/core/transactions";
import type { Db } from "../db";
import * as s from "../db/schema";
import {
  type Base, type LiveTx, type SearchParams, type Snapshot, type TxRow, accountLabel, dateParam, everyAccount, inWindow, loadBase, param, profileParam, snapshot,
} from "./common";

export const PAGE_SIZE = 50;

/** The phone's period chips (TimePeriod): the cycle ones follow the budget cycle start day. */
export const TX_PERIODS = { cycle: "This cycle", last: "Last cycle", fy: "This FY", all: "All time", custom: "Custom" } as const;
export type TxPeriod = keyof typeof TX_PERIODS;

/**
 * getCycleAwareDateRange: this and last cycle; the Indian financial year (1 April to
 * today); all time; custom is the dates given, either end open.
 */
export function txPeriodWindow(period: TxPeriod, today: LocalDate, startDay: number, from: LocalDate | null, to: LocalDate | null): [LocalDate | null, LocalDate | null] {
  const cycle = currentCycle(today, startDay);
  switch (period) {
    case "cycle": return [cycle[0], cycle[1]];
    case "last": return [...previousCycle(cycle, startDay)];
    case "fy": {
      const year = Number(today.slice(0, 4)) - (Number(today.slice(5, 7)) >= 4 ? 0 : 1);
      return [`${year}-04-01`, today];
    }
    case "all": return [null, null];
    case "custom": return [from, to];
  }
}

export interface TransactionFilters {
  q: string;
  /** No period and no dates is this cycle, as the phone opens; any date makes it custom. */
  period: TxPeriod;
  /** The window the period resolves to. */
  from: string | null;
  to: string | null;
  type: TypeFilter;
  category: string | null;
  account: string | null;
  currency: string | null;
  tag: string | null;
  /** null = all profiles. */
  profile: number | null;
  page: number;
}

/** The filters as the URL gives them; anything unreadable is no filter. */
export function readFilters(sp: SearchParams, base: Base, profiles: readonly { sourceId: number }[]): TransactionFilters {
  const type = (param(sp, "type") ?? "ALL").toUpperCase() as TypeFilter;
  const page = Number(param(sp, "page") ?? "1");
  const text = (k: string) => param(sp, k)?.trim() || null;
  const from = dateParam(param(sp, "from"));
  const to = dateParam(param(sp, "to"));
  const asked = param(sp, "period") ?? "";
  const period: TxPeriod = from || to ? "custom" : asked in TX_PERIODS && asked !== "custom" ? asked as TxPeriod : "cycle";
  const [lo, hi] = txPeriodWindow(period, base.today, base.settings.cycleStartDay, from, to);
  return {
    q: param(sp, "q")?.trim() ?? "",
    period,
    from: lo,
    to: hi,
    type: TYPE_FILTERS.includes(type) ? type : "ALL",
    category: text("category"),
    account: text("account"),
    currency: text("currency"),
    tag: text("tag"),
    profile: profileParam(sp, base.settings, profiles),
    page: Number.isSafeInteger(page) && page > 0 ? page : 1,
  };
}

/**
 * The phone's list steps, in its order: window, categories, type, search, tracked accounts
 * and profile, account, tag, currency, newest first. [shownAmount] is a split row's share
 * under a category filter. Every step is a port in src/core/transactions.ts or scope.ts.
 */
function filtered(snap: Snapshot, base: Base, f: TransactionFilters) {
  const rows = inWindow(snap.transactions, f.from, f.to);
  let list: LiveTx[] = rows;
  const categorySet = f.category ? new Set([f.category]) : null;
  if (categorySet) list = filterByCategories(list, categorySet, snap.splits);
  const shares = categorySet ? new CategorySplitShares(categorySet, snap.splits) : null;
  const shownAmount = (tx: LiveTx): Dec => shares?.shownAmount(tx) ?? dec(tx.amount);
  list = filterByType(list, f.type);
  list = filterBySearch(list, f.q, snap.tagsById, snap.aliasByMerchant, shares ? shownAmount : undefined);
  list = list.filter(trackedRowsFilter(f.profile, snap.latest, base.settings.ignored, snap.cards));
  list = filterByAccount(list, f.account);
  list = filterByTag(list, f.tag, snap.tagsById);
  // The currency picker offers what's left before the currency itself narrows it.
  const currencies = sortCurrencies(list.map((t) => t.currency));
  if (f.currency) list = list.filter((t) => t.currency.toUpperCase() === f.currency!.toUpperCase());
  // The snapshot is already newest first.
  const totalsOf = (some: LiveTx[]) => currencyGroupedTotals(shares ? some.map((t) => shares.forTotals(t)).filter((t): t is LiveTx => t != null) : some);
  return { list, totals: totalsOf(list), totalsOf, currencies, shownAmount, rows };
}

export interface ListRow {
  id: number;
  dateTime: string;
  merchant: string;
  category: string;
  type: string;
  amount: string;
  currency: string;
  account: string | null;
  /** Some or all of it isn't counted in totals (a loan, a lent share, excluded). */
  partlyCounted: boolean;
  avatar: Avatar;
  /** Its category's colour, for the chip that names it. */
  tone: Tone;
}

/** A day's heading: what came in less what was spent, per currency, and both where money went both ways. */
export interface DayTotal { net: [string, Dec][]; inOut: { currency: string; moneyIn: Dec; moneyOut: Dec }[] }

/**
 * The phone's day subtotals (TransactionDaySubtotals.kt, daySubtotals) from a day's own totals: net
 * largest first with balanced currencies left out, in and out busiest first. Card spend, transfers
 * and investments stay out, as they do of the list's Net. Currencies are never added together.
 */
export function dayTotal(t: CurrencyGroupedTotals): DayTotal {
  const all = t.currencies.map((c) => t.byCurrency.get(c)!);
  return {
    net: all.filter((x) => !x.net.isZero()).sort((a, b) => b.net.abs().cmp(a.net.abs())).map((x) => [x.currency, x.net]),
    inOut: all.filter((x) => x.income.gt(0) && x.expenses.gt(0)).sort((a, b) => b.income.plus(b.expenses).cmp(a.income.plus(a.expenses)))
      .map((x) => ({ currency: x.currency, moneyIn: x.income, moneyOut: x.expenses })),
  };
}

export interface TransactionListView {
  base: Base;
  filters: TransactionFilters;
  rows: ListRow[];
  /** Each shown day ("YYYY-MM-DD") → its totals, the whole day's even when a page cuts it. */
  days: Map<string, DayTotal>;
  count: number;
  pages: number;
  totals: CurrencyGroupedTotals;
  options: {
    categories: string[];
    accounts: { key: string; label: string }[];
    currencies: string[];
    tags: string[];
    profiles: { id: number; name: string }[];
  };
}

export async function transactionList(db: Db, userId: string, sp: SearchParams): Promise<TransactionListView | null> {
  const base = await loadBase(db, userId);
  if (!base) return null;
  const snap = await snapshot(db, base);
  const filters = readFilters(sp, base, snap.profiles);
  const r = filtered(snap, base, filters);
  const accounts = everyAccount(snap.balances);
  const labelOf = new Map(accounts.map((a) => [a.key, a.label]));
  const pages = Math.max(1, Math.ceil(r.list.length / PAGE_SIZE));
  const page = Math.min(filters.page, pages);
  const rows = r.list.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE).map((t): ListRow => {
    const key = `${t.bankName}_${t.accountNumber}`;
    const shown = r.shownAmount(t);
    const merchant = snap.aliasByMerchant.get(t.merchantName) ?? t.merchantName;
    return {
      id: t.sourceId,
      dateTime: t.dateTime,
      merchant,
      avatar: snap.styles.transaction(merchant, t.category),
      tone: snap.styles.tone(t.category),
      category: t.category,
      type: t.transactionType,
      amount: shown.toFixed(),
      currency: t.currency,
      account: t.bankName ? labelOf.get(key) ?? accountLabel({ bankName: t.bankName, accountLast4: t.accountNumber ?? "" }) : null,
      partlyCounted: forTotals(t) !== t,
    };
  });
  const shownDays = new Map<string, LiveTx[]>(rows.map((t) => [t.dateTime.slice(0, 10), []]));
  for (const t of r.list) shownDays.get(t.dateTime.slice(0, 10))?.push(t);
  return {
    base,
    filters: { ...filters, page },
    rows,
    days: new Map([...shownDays].map(([day, list]) => [day, dayTotal(r.totalsOf(list))])),
    count: r.list.length,
    pages,
    totals: r.totals,
    options: {
      categories: filterableCategories(r.rows, snap.splits, parentNameOf(snap.categories)),
      accounts: accounts.map((a) => ({ key: a.key, label: a.label })).sort((a, b) => a.label.localeCompare(b.label)),
      currencies: r.currencies,
      tags: snap.tags,
      profiles: snap.profiles.map((p) => ({ id: p.sourceId, name: p.name })),
    },
  };
}

// ── CSV ──────────────────────────────────────────────────────────────────────

/** A cell a spreadsheet would read as a formula gets a leading apostrophe; quotes are doubled. */
export function csvCell(value: string): string {
  const safe = /^[=+\-@\t\r]/.test(value) ? `'${value}` : value;
  return /[",\r\n]/.test(safe) ? `"${safe.replaceAll('"', '""')}"` : safe;
}

const CSV_HEAD = ["Date", "Merchant", "Category", "Type", "Amount", "Currency", "Account", "Description", "Reference", "Tags"];

/** The whole filtered list (every page) as CSV. Amounts are the stored decimal strings. */
export async function transactionsCsv(db: Db, userId: string, sp: SearchParams): Promise<string> {
  const base = await loadBase(db, userId);
  const lines = [CSV_HEAD.map(csvCell).join(",")];
  if (base) {
    const snap = await snapshot(db, base);
    const r = filtered(snap, base, readFilters(sp, base, snap.profiles));
    const labelOf = new Map(everyAccount(snap.balances).map((a) => [a.key, a.label]));
    for (const t of r.list) {
      const key = `${t.bankName}_${t.accountNumber}`;
      lines.push([
        t.dateTime.replace(" ", "T"), t.merchantName, t.category, t.transactionType, r.shownAmount(t).toFixed(), t.currency,
        t.bankName ? labelOf.get(key) ?? accountLabel({ bankName: t.bankName, accountLast4: t.accountNumber ?? "" }) : "",
        t.description ?? "", t.reference ?? "", (snap.tagsById.get(t.sourceId) ?? []).join("; "),
      ].map(csvCell).join(","));
    }
  }
  return `${lines.join("\r\n")}\r\n`;
}

// ── Detail ───────────────────────────────────────────────────────────────────

export interface TransactionDetailView {
  base: Base;
  tx: TxRow;
  merchantAlias: string | null;
  avatar: Avatar;
  /** Its category's own picture and colour. */
  category: { avatar: Avatar; tone: Tone };
  /** The part totals count, when it isn't the whole amount. */
  counted: string | null;
  splits: { id: number; category: string; amount: string; counted: string | null }[];
  tags: string[];
  group: { name: string; note: string | null } | null;
  account: { key: string; label: string } | null;
  profile: string | null;
  /** The other legs of its transfer pair. */
  pair: { id: number; merchant: string; amount: string; currency: string; account: string | null; dateTime: string }[];
}

/** One of the user's transactions by its phone id; null when it isn't theirs, is deleted or doesn't exist. */
export async function transactionDetail(db: Db, userId: string, id: number): Promise<TransactionDetailView | null> {
  const base = await loadBase(db, userId);
  if (!base || !Number.isSafeInteger(id)) return null;
  const t = s.transactions;
  const [tx] = await db.select().from(t).where(and(eq(t.userId, userId), eq(t.sourceId, id), eq(t.isDeleted, false))).limit(1);
  if (!tx) return null;
  const ts = s.transactionSplits, tt = s.transactionTags;
  const [splits, tags, group, alias, balances, profile, pair] = await Promise.all([
    db.select().from(ts).where(and(eq(ts.userId, userId), eq(ts.transactionId, id))).orderBy(ts.sourceId),
    db.select({ name: s.tags.name }).from(tt)
      .innerJoin(s.tags, and(eq(s.tags.userId, tt.userId), eq(s.tags.sourceId, tt.tagId)))
      .where(and(eq(tt.userId, userId), eq(tt.transactionId, id))),
    tx.groupId == null ? [] : db.select().from(s.transactionGroups).where(and(eq(s.transactionGroups.userId, userId), eq(s.transactionGroups.sourceId, tx.groupId))),
    db.select().from(s.merchantAliases).where(and(eq(s.merchantAliases.userId, userId), eq(s.merchantAliases.merchantName, tx.merchantName))),
    db.select().from(s.accountBalances).where(eq(s.accountBalances.userId, userId)),
    tx.profileId == null ? [] : db.select().from(s.profiles).where(and(eq(s.profiles.userId, userId), eq(s.profiles.sourceId, tx.profileId))),
    tx.transferPairId == null ? [] : db.select().from(t).where(and(eq(t.userId, userId), eq(t.transferPairId, tx.transferPairId), eq(t.isDeleted, false))),
  ]);
  const accounts = everyAccount(balances);
  const labelOf = new Map(accounts.map((a) => [a.key, a.label]));
  const label = (bank: string | null, last4: string | null) =>
    bank ? labelOf.get(`${bank}_${last4}`) ?? accountLabel({ bankName: bank, accountLast4: last4 ?? "" }) : null;
  const cut = withSplitsForTotals({ transaction: tx, splits });
  const countedSplit = new Map(cut?.splits.map((sp) => [sp.sourceId, sp.amount]) ?? []);
  const key = `${tx.bankName}_${tx.accountNumber}`;
  const styles = (await snapshot(db, base)).styles;
  return {
    base,
    tx,
    merchantAlias: alias[0]?.alias ?? null,
    avatar: styles.transaction(alias[0]?.alias ?? tx.merchantName, tx.category),
    category: { avatar: styles.category(tx.category), tone: styles.tone(tx.category) },
    counted: cut == null ? "0" : cut.transaction === tx ? null : cut.transaction.amount,
    splits: splits.map((sp) => {
      const c = cut == null ? "0" : countedSplit.get(sp.sourceId) ?? sp.amount;
      return { id: sp.sourceId, category: sp.category, amount: sp.amount, counted: dec(c).eq(dec(sp.amount)) ? null : c };
    }),
    tags: tags.map((x) => x.name),
    group: group[0] ? { name: group[0].name, note: group[0].note } : null,
    account: tx.bankName ? { key, label: label(tx.bankName, tx.accountNumber)! } : null,
    profile: profile[0]?.name ?? null,
    pair: pair.filter((p) => p.sourceId !== tx.sourceId).map((p) => ({
      id: p.sourceId, merchant: p.merchantName, amount: p.amount, currency: p.currency, account: label(p.bankName, p.accountNumber), dateTime: p.dateTime,
    })),
  };
}
