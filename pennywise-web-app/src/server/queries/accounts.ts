import "server-only";
import type { Avatar, Tone } from "@/core/icons";
import { type NetWorthTotal, netWorth, netWorthGroup } from "@/core/networth";
import { rateConverter } from "@/core/rates";
import { EXPENSE, INCOME } from "@/core/rows";
import { isIgnored } from "@/core/scope";
import { rowsOfAccount } from "@/core/transactions";
import { forTotals } from "@/core/ledger";
import { type LocalDateTime, lengthOfMonth, localDateTime, parseDate, plusDays, plusMonths, startOfDay, yearMonthOf } from "@/core/dates";
import { type Dec, ZERO, dec } from "@/core/decimal";
import type { Db } from "../db";
import { type Base, type BalanceDbRow, type LiveTx, type SearchParams, accountLabel, everyAccount, loadBase, param, snapshot } from "./common";
import { PAGE_SIZE } from "./transactions";

/** An account as a list shows it. Its balance is in [currency], the account's resolved one. */
export interface AccountItem {
  key: string;
  label: string;
  bankName: string;
  last4: string;
  type: string;
  balance: string;
  currency: string;
  /** Cards: the limit, when known. The balance is what's outstanding. */
  creditLimit: string | null;
  isCard: boolean;
  isLoan: boolean;
  hidden: boolean;
  notCounted: boolean;
  profile: string | null;
  updated: string;
}

export interface AccountSection { title: string; accounts: AccountItem[] }

/** AccountTypeExtensions.getAccountType: loan and card from their flags, else the stored type. */
export function accountType(a: Pick<BalanceDbRow, "accountType" | "isCreditCard">): string {
  if ((a.accountType ?? "").toUpperCase() === "LOAN") return "LOAN";
  if (a.isCreditCard) return "CREDIT";
  const t = (a.accountType ?? "").toUpperCase();
  return ["SAVINGS", "CURRENT", "CREDIT", "CASH", "LOAN", "INVESTMENT", "PROPERTY"].includes(t) ? t : "SAVINGS";
}

const TYPE_LABEL: Record<string, string> = {
  SAVINGS: "Savings", CURRENT: "Current", CREDIT: "Credit card", CASH: "Cash", LOAN: "Loan", INVESTMENT: "Investment", PROPERTY: "Property",
};
export const typeLabel = (type: string) => TYPE_LABEL[type] ?? type;

const groupName = (a: BalanceDbRow) => a.accountGroup?.trim() || null;

function item(a: BalanceDbRow, key: string, label: string, profiles: Map<number, string>, showProfile: boolean): AccountItem {
  const type = accountType(a);
  return {
    key, label, bankName: a.bankName, last4: a.accountLast4, type, balance: a.balance, currency: a.currency,
    creditLimit: a.isCreditCard ? a.creditLimit : null, isCard: netWorthGroup(a) === "CARDS", isLoan: netWorthGroup(a) === "LOANS",
    hidden: a.isHidden, notCounted: !a.includeInNetWorth, profile: showProfile ? profiles.get(a.profileId) ?? null : null,
    updated: a.timestamp,
  };
}

export interface AccountsView {
  base: Base;
  sections: AccountSection[];
  /** Left out of net worth by the user. */
  notCounted: AccountItem[];
  /** SMS no longer tracked (ignored on the phone). */
  ignored: AccountItem[];
  archived: AccountItem[];
  count: number;
  /** Net worth per currency over every profile, as the Net Worth screen counts it. */
  totals: NetWorthTotal[];
}

/**
 * Manage Accounts' buckets (ManageAccountBuckets.kt and the screen's sections): ignored and
 * archived apart; the rest by type (bank, cards, cash and wallets, investments, property,
 * loans), then the user's groups (case ignored, A–Z, named as first written). Hidden accounts
 * stay in their section, marked. Accounts left out of net worth get their own "Not counted"
 * section, as on the Net Worth screen.
 */
export async function accountsView(db: Db, userId: string): Promise<AccountsView | null> {
  const base = await loadBase(db, userId);
  if (!base) return null;
  const snap = await snapshot(db, base);
  const profiles = new Map(snap.profiles.map((p) => [p.sourceId, p.name]));
  const all = everyAccount(snap.balances).map((a) => ({ ...a, item: item(a.row, a.key, a.label, profiles, snap.profiles.length > 1) }));
  const ignoredKeys = new Set(base.settings.ignored);
  const ignored = all.filter((a) => isIgnored(ignoredKeys, a.row.bankName, a.row.accountLast4));
  const tracked = all.filter((a) => !ignored.includes(a));
  const archived = tracked.filter((a) => a.row.isArchived);
  const open = tracked.filter((a) => !a.row.isArchived);
  const notCounted = open.filter((a) => !a.row.includeInNetWorth);
  const counted = open.filter((a) => a.row.includeInNetWorth);

  const byName = (x: { label: string }, y: { label: string }) => x.label.localeCompare(y.label);
  const groups = new Map<string, { title: string; accounts: typeof counted }>();
  for (const a of counted) {
    const g = groupName(a.row);
    if (!g) continue;
    const held = groups.get(g.toLowerCase());
    if (held) held.accounts.push(a);
    else groups.set(g.toLowerCase(), { title: g, accounts: [a] });
  }
  const ungrouped = counted.filter((a) => !groupName(a.row));
  const isCashOrWallet = (a: BalanceDbRow) => accountType(a) === "CASH" || a.accountLast4 === "WALLET";
  const typeSections: [string, (a: BalanceDbRow) => boolean][] = [
    ["Bank accounts", (a) => !a.isCreditCard && accountType(a) !== "LOAN" && !isCashOrWallet(a) && !["INVESTMENT", "PROPERTY"].includes(accountType(a))],
    ["Credit cards", (a) => a.isCreditCard && accountType(a) !== "LOAN"],
    ["Cash and wallets", (a) => !a.isCreditCard && accountType(a) !== "LOAN" && isCashOrWallet(a)],
    ["Investments", (a) => !a.isCreditCard && accountType(a) === "INVESTMENT"],
    ["Property", (a) => !a.isCreditCard && accountType(a) === "PROPERTY"],
    ["Loan accounts", (a) => accountType(a) === "LOAN"],
  ];
  const sections: AccountSection[] = [
    ...typeSections.map(([title, keep]) => ({ title, accounts: ungrouped.filter((a) => keep(a.row)).sort(byName).map((a) => a.item) })),
    ...[...groups.values()].sort((x, y) => x.title.toLowerCase().localeCompare(y.title.toLowerCase()))
      .map((g) => ({ title: g.title, accounts: g.accounts.sort(byName).map((a) => a.item) })),
  ].filter((sec) => sec.accounts.length > 0);
  return {
    base, sections,
    notCounted: notCounted.sort(byName).map((a) => a.item),
    ignored: ignored.sort(byName).map((a) => a.item),
    archived: archived.sort(byName).map((a) => a.item),
    count: all.length,
    totals: netWorth({ balances: snap.balances, ignored: base.settings.ignored, profileId: null, countLentBorrowed: base.settings.countLentBorrowed, loans: snap.loans }).totals,
  };
}

/** An account page's periods (AccountDetailViewModel's DateRange), counted back from now to the minute. */
export const ACCOUNT_RANGES = { "7d": "Last 7 days", "30d": "Last 30 days", "3m": "Last 3 months", "6m": "Last 6 months", "1y": "Last year", all: "All time" } as const;
export type AccountRange = keyof typeof ACCOUNT_RANGES;

/** LocalDateTime.minusDays / minusMonths: a month back keeps the day, or takes that month's last. */
function back(now: LocalDateTime, { days = 0, months = 0 }: { days?: number; months?: number }): LocalDateTime {
  const day = plusDays(now.slice(0, 10), -days);
  const ym = plusMonths(yearMonthOf(day), -months);
  const [y, m] = ym.split("-").map(Number) as [number, number];
  return `${ym}-${String(Math.min(parseDate(day).day, lengthOfMonth(y, m))).padStart(2, "0")}${now.slice(10)}`;
}

/** Where a range starts, and its chart, which reaches a little further back for context. Null is the beginning. */
export function rangeStarts(range: AccountRange, now: LocalDateTime): { from: LocalDateTime | null; chartFrom: LocalDateTime | null } {
  switch (range) {
    case "7d": return { from: back(now, { days: 7 }), chartFrom: back(now, { days: 14 }) };
    case "30d": return { from: back(now, { days: 30 }), chartFrom: back(now, { months: 2 }) };
    case "3m": return { from: back(now, { months: 3 }), chartFrom: back(now, { months: 4 }) };
    case "6m": return { from: back(now, { months: 6 }), chartFrom: back(now, { months: 8 }) };
    case "1y": return { from: back(now, { months: 12 }), chartFrom: back(now, { months: 15 }) };
    case "all": return { from: null, chartFrom: null };
  }
}

/** What came into and went out of the account in the range, in one currency. */
export interface AccountTotals {
  currency: string;
  income: Dec;
  expenses: Dec;
  net: Dec;
  /** Some of it was converted from another currency, so the figures are estimates. */
  estimated: boolean;
  /** Currencies with no rate into [currency]: left out, never counted at face value. */
  leftOut: string[];
}

export interface AccountDetailView {
  base: Base;
  range: AccountRange;
  totals: AccountTotals;
  account: AccountItem & { group: string | null; note: string | null; archived: boolean; ignored: boolean };
  /** Each day's closing balance in the range's chart, oldest first. */
  history: { at: string; balance: string }[];
  rows: { id: number; dateTime: string; merchant: string; category: string; type: string; amount: string; currency: string; partlyCounted: boolean; avatar: Avatar; tone: Tone; reimbursement: string | null }[];
  count: number;
  page: number;
  pages: number;
  /** In net worth: counted, its profile in scope. */
  countsInNetWorth: boolean;
}

/**
 * AccountDetailViewModel's totals: what came in and what went out, in [currency]. Card spend,
 * transfers and investments are neither, as on the phone.
 */
function accountTotals(rows: readonly LiveTx[], currency: string, convert: ReturnType<typeof rateConverter>): AccountTotals {
  let income = ZERO, expenses = ZERO, estimated = false;
  const leftOut = new Set<string>();
  for (const t of rows) {
    if (t.transactionType !== INCOME && t.transactionType !== EXPENSE) continue;
    const amount = convert(dec(t.amount), t.currency, currency);
    if (amount == null) { leftOut.add(t.currency); continue; }
    if (t.currency.toUpperCase() !== currency.toUpperCase()) estimated = true;
    if (t.transactionType === INCOME) income = income.plus(amount);
    else expenses = expenses.plus(amount);
  }
  return { currency, income, expenses, net: income.minus(expenses), estimated, leftOut: [...leftOut].sort() };
}

/** One account by its key ("bankName_accountLast4"), its balance history and its transactions. */
export async function accountDetail(db: Db, userId: string, key: string, sp: SearchParams = {}): Promise<AccountDetailView | null> {
  const base = await loadBase(db, userId);
  if (!base) return null;
  const snap = await snapshot(db, base);
  const found = everyAccount(snap.balances).find((a) => a.key === key);
  if (!found) return null;
  const a = found.row;
  const profiles = new Map(snap.profiles.map((p) => [p.sourceId, p.name]));
  const asked = param(sp, "range") ?? "";
  const range: AccountRange = Object.hasOwn(ACCOUNT_RANGES, asked) ? (asked as AccountRange) : "30d";
  const now = localDateTime(base.backupCreated ?? startOfDay(base.today));
  const { from, chartFrom } = rangeStarts(range, now);
  const closing = new Map(snap.balances
    .filter((b) => b.bankName === a.bankName && b.accountLast4 === a.accountLast4)
    .map((b) => ({ at: localDateTime(b.timestamp), id: b.sourceId, balance: b.balance }))
    .sort((x, y) => (x.at < y.at ? -1 : x.at > y.at ? 1 : x.id - y.id))
    .map(({ at, balance }) => [at.slice(0, 10), { at, balance }]));
  const history = [...closing.values()].filter((h) => chartFrom == null || h.at >= chartFrom);
  // The app stops at its own now. A row added here since the phone last synced (its id is still negative) is later than that, and counts.
  const list = rowsOfAccount(snap.transactions, a).filter((t) => from == null || (t.at > from && (t.at < now || t.sourceId < 0)));
  const totals = accountTotals(list, base.settings.unified ? base.settings.displayCurrency : a.currency, rateConverter(snap.rates));
  const pages = Math.max(1, Math.ceil(list.length / PAGE_SIZE));
  const askedPage = Number(param(sp, "page") ?? "1");
  const page = Math.min(Number.isSafeInteger(askedPage) && askedPage > 0 ? askedPage : 1, pages);
  const nw = netWorth({ balances: snap.balances, ignored: base.settings.ignored, profileId: null, countLentBorrowed: false, loans: [] });
  return {
    base, range, totals,
    account: {
      ...item(a, found.key, accountLabel(a), profiles, snap.profiles.length > 1),
      group: groupName(a), note: a.accountNote, archived: a.isArchived,
      ignored: isIgnored(new Set(base.settings.ignored), a.bankName, a.accountLast4),
    },
    history,
    rows: list.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE).map((t) => {
      const merchant = snap.aliasByMerchant.get(t.merchantName) ?? t.merchantName;
      return {
        id: t.sourceId, dateTime: t.dateTime, merchant, category: t.category,
        type: t.transactionType, amount: t.amount, currency: t.currency, partlyCounted: forTotals(t) !== t, reimbursement: t.reimbursementStatus ?? null,
        avatar: snap.styles.transaction(merchant, t.category), tone: snap.styles.tone(t.category),
      };
    }),
    count: list.length,
    page,
    pages,
    countsInNetWorth: nw.accounts.some((x) => x.bankName === a.bankName && x.accountLast4 === a.accountLast4),
  };
}
