import "server-only";
import type { Avatar, Tone } from "@/core/icons";
import { type NetWorthTotal, netWorth, netWorthGroup } from "@/core/networth";
import { isIgnored, keyFor } from "@/core/scope";
import { filterByAccount } from "@/core/transactions";
import { forTotals } from "@/core/ledger";
import { localDateTime } from "@/core/dates";
import type { Db } from "../db";
import { type Base, type BalanceDbRow, type SearchParams, accountLabel, everyAccount, loadBase, param, snapshot } from "./common";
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

export interface AccountDetailView {
  base: Base;
  account: AccountItem & { group: string | null; note: string | null; archived: boolean; ignored: boolean };
  /** Every balance snapshot, oldest first. */
  history: { at: string; balance: string }[];
  rows: { id: number; dateTime: string; merchant: string; category: string; type: string; amount: string; currency: string; partlyCounted: boolean; avatar: Avatar; tone: Tone }[];
  count: number;
  page: number;
  pages: number;
  /** In net worth: counted, its profile in scope. */
  countsInNetWorth: boolean;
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
  const history = snap.balances
    .filter((b) => b.bankName === a.bankName && b.accountLast4 === a.accountLast4)
    .map((b) => ({ at: localDateTime(b.timestamp), id: b.sourceId, balance: b.balance }))
    .sort((x, y) => (x.at < y.at ? -1 : x.at > y.at ? 1 : x.id - y.id))
    .map(({ at, balance }) => ({ at, balance }));
  const list = filterByAccount(snap.transactions, keyFor(a.bankName, a.accountLast4));
  const pages = Math.max(1, Math.ceil(list.length / PAGE_SIZE));
  const asked = Number(param(sp, "page") ?? "1");
  const page = Math.min(Number.isSafeInteger(asked) && asked > 0 ? asked : 1, pages);
  const nw = netWorth({ balances: snap.balances, ignored: base.settings.ignored, profileId: null, countLentBorrowed: false, loans: [] });
  return {
    base,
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
        type: t.transactionType, amount: t.amount, currency: t.currency, partlyCounted: forTotals(t) !== t,
        avatar: snap.styles.transaction(merchant, t.category), tone: snap.styles.tone(t.category),
      };
    }),
    count: list.length,
    page,
    pages,
    countsInNetWorth: nw.accounts.some((x) => x.bankName === a.bankName && x.accountLast4 === a.accountLast4),
  };
}
