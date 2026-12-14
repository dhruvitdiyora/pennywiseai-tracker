import "server-only";
import { and, eq } from "drizzle-orm";
import { clampStartDay } from "@/core/cycle";
import { type LocalDate, type LocalDateTime, endOfDaySeconds, localDateTime, parseDate, startOfDay } from "@/core/dates";
import { CategoryStyles } from "@/core/icons";
import { latestBalances, netWorthAccounts } from "@/core/networth";
import type { BalanceRow } from "@/core/rows";
import { keyFor } from "@/core/scope";
import type { Db } from "../db";
import * as s from "../db/schema";
import { getImportInfo } from "../import/store";

/** The app's settings the figures follow, with the app's defaults. */
export interface Settings {
  countCreditAsExpense: boolean;
  countLentBorrowed: boolean;
  unified: boolean;
  cycleStartDay: number;
  /** The profile the phone had selected; null = all. */
  profileId: number | null;
  baseCurrency: string;
  displayCurrency: string;
  /** IgnoredAccountsStore's keys, as stored. */
  ignored: string[];
}

export function readSettings(raw: Record<string, unknown>): Settings {
  const bool = (k: string, d: boolean) => (typeof raw[k] === "boolean" ? (raw[k] as boolean) : d);
  const str = (k: string) => (typeof raw[k] === "string" && raw[k] !== "" ? (raw[k] as string) : null);
  const base = str("base_currency") ?? "INR";
  return {
    countCreditAsExpense: bool("count_credit_as_expense", false),
    countLentBorrowed: bool("count_lent_borrowed_in_net_worth", false),
    unified: bool("unified_currency_mode", false),
    cycleStartDay: clampStartDay(typeof raw.budget_cycle_start_day === "number" ? raw.budget_cycle_start_day : 1),
    profileId: typeof raw.selected_profile_id === "number" ? raw.selected_profile_id : null,
    baseCurrency: base,
    displayCurrency: str("display_currency") ?? base,
    ignored: Array.isArray(raw.ignored_accounts) ? (raw.ignored_accounts as unknown[]).filter((k): k is string => typeof k === "string") : [],
  };
}

/** What every screen starts from: when the backup was made, and the settings in it. */
export interface Base {
  /** Whose data this is: every read after this is scoped to them. */
  userId: string;
  /** When this snapshot was imported: it keys the in-memory copy ([snapshot]). */
  importedAt: Date;
  backupCreated: string | null;
  /** The data came from a phone or a backup file, so it is from a moment worth saying. Data kept on the site alone is from now. */
  fromElsewhere: boolean;
  settings: Settings;
  /**
   * The day the figures are "as of": the backup's own date, so "this cycle" is the cycle
   * the phone showed when the backup was made. With no date in the file, the server's (UTC) today.
   */
  today: LocalDate;
}

/** "Now" on the clock of an IANA time zone, as the phone writes a local time; null when the zone isn't one. */
export function nowIn(zone: unknown, now: Date): string | null {
  if (typeof zone !== "string" || !zone) return null;
  try {
    // Swedish dates are ISO: "2026-12-14 13:05:09".
    return new Intl.DateTimeFormat("sv-SE", { timeZone: zone, dateStyle: "short", timeStyle: "medium" }).format(now).replace(" ", "T");
  } catch {
    return null;
  }
}

/** The signed-in user's import, or null when they have none. Every screen starts here. */
export async function loadBase(db: Db, userId: string, now = new Date()): Promise<Base | null> {
  const info = await getImportInfo(db, userId);
  if (!info) return null;
  // Data started on the site has no phone to say when it is from: it is always as of now, where the person is.
  const asOf = info.backupCreated ?? nowIn(info.settings.web_time_zone, now);
  return {
    userId,
    importedAt: info.importedAt,
    backupCreated: asOf,
    fromElsewhere: info.backupCreated !== null || info.settings.web_time_zone === undefined,
    settings: readSettings(info.settings),
    today: asOf?.slice(0, 10) ?? now.toISOString().slice(0, 10),
  };
}

/** One user's live (not deleted) transactions. */
export function liveTransactions(db: Db, userId: string) {
  return db.select().from(s.transactions).where(and(eq(s.transactions.userId, userId), eq(s.transactions.isDeleted, false)));
}
export type TxRow = Awaited<ReturnType<typeof liveTransactions>>[number];
/** A live transaction with its time in the fixed-width form ([localDateTime]), for comparing. */
export type LiveTx = TxRow & { at: LocalDateTime };

/**
 * A user's imported snapshot, read once per import and kept in memory. A backup only changes
 * when the next one is imported, and reading 20,000 rows out of the database each request
 * is most of a page's time; the copy is keyed by the import's time, so a new import (or a
 * delete, which leaves no import) is never served from an old copy.
 */
export interface Snapshot {
  /** Newest first; rows at the same time in id order, as the app's date-range read leaves them. */
  transactions: LiveTx[];
  splits: (typeof s.transactionSplits.$inferSelect)[];
  tagsById: Map<number, string[]>;
  tags: string[];
  aliasByMerchant: Map<string, string>;
  balances: BalanceDbRow[];
  latest: BalanceDbRow[];
  cards: (typeof s.cards.$inferSelect)[];
  categories: (typeof s.categories.$inferSelect)[];
  profiles: (typeof s.profiles.$inferSelect)[];
  loans: (typeof s.loans.$inferSelect)[];
  loanShares: (typeof s.loanShares.$inferSelect)[];
  rates: (typeof s.exchangeRates.$inferSelect)[];
  /** Picks each row's avatar the way the app does. */
  styles: CategoryStyles;
}

/** Per database, per user: one user's copy is never served to another. */
const cache = new WeakMap<Db, Map<string, { key: number; data: Promise<Snapshot> }>>();

async function readSnapshot(db: Db, userId: string): Promise<Snapshot> {
  const [rows, splits, tagRows, tags, aliases, balances, cards, categories, profiles, loans, loanShares, rates] = await Promise.all([
    liveTransactions(db, userId),
    db.select().from(s.transactionSplits).where(eq(s.transactionSplits.userId, userId)),
    db.select().from(s.transactionTags).where(eq(s.transactionTags.userId, userId)),
    db.select().from(s.tags).where(eq(s.tags.userId, userId)),
    db.select().from(s.merchantAliases).where(eq(s.merchantAliases.userId, userId)),
    db.select().from(s.accountBalances).where(eq(s.accountBalances.userId, userId)),
    db.select().from(s.cards).where(eq(s.cards.userId, userId)),
    db.select().from(s.categories).where(eq(s.categories.userId, userId)),
    db.select().from(s.profiles).where(eq(s.profiles.userId, userId)).orderBy(s.profiles.sortOrder, s.profiles.sourceId),
    db.select().from(s.loans).where(eq(s.loans.userId, userId)),
    db.select().from(s.loanShares).where(eq(s.loanShares.userId, userId)),
    db.select().from(s.exchangeRates).where(eq(s.exchangeRates.userId, userId)),
  ]);
  const tagName = new Map(tags.map((t) => [t.sourceId, t.name]));
  const tagsById = new Map<number, string[]>();
  for (const r of tagRows) {
    const name = tagName.get(r.tagId);
    if (name != null) tagsById.set(r.transactionId, [...(tagsById.get(r.transactionId) ?? []), name]);
  }
  const transactions = rows.map((t) => ({ ...t, at: localDateTime(t.dateTime) }))
    .sort((a, b) => (a.at < b.at ? 1 : a.at > b.at ? -1 : a.sourceId - b.sourceId));
  return {
    transactions, splits, tagsById, tags: [...new Set(tags.map((t) => t.name))].sort((a, b) => a.localeCompare(b)),
    aliasByMerchant: new Map(aliases.map((a) => [a.merchantName, a.alias])),
    balances, latest: latestBalances(balances), cards, categories, profiles, loans, loanShares, rates,
    styles: new CategoryStyles(categories),
  };
}

/** The snapshot of [base]'s user. */
export function snapshot(db: Db, base: Base): Promise<Snapshot> {
  const key = base.importedAt.getTime();
  let users = cache.get(db);
  if (!users) cache.set(db, (users = new Map()));
  const held = users.get(base.userId);
  if (held && held.key === key) return held.data;
  const data = readSnapshot(db, base.userId);
  users.set(base.userId, { key, data });
  data.catch(() => { if (users.get(base.userId)?.data === data) users.delete(base.userId); });
  return data;
}

/** Drops a user's in-memory copy, e.g. when their account is deleted. */
export function forgetSnapshot(db: Db, userId: string) {
  cache.get(db)?.delete(userId);
}

/** The app's date-range read on live rows: from [from] (00:00) to [to] at 23:59:59. */
export function inWindow<T extends { at: LocalDateTime }>(rows: readonly T[], from: LocalDate | null, to: LocalDate | null): T[] {
  if (from == null && to == null) return [...rows];
  const lo = from == null ? null : startOfDay(from);
  const hi = to == null ? null : endOfDaySeconds(to);
  return rows.filter((t) => (lo == null || t.at >= lo) && (hi == null || t.at <= hi));
}

export type BalanceDbRow = typeof s.accountBalances.$inferSelect;

/** A date from the URL, or null when it isn't one. */
export function dateParam(v: string | undefined): LocalDate | null {
  if (!v) return null;
  try {
    parseDate(v);
    return v;
  } catch {
    return null;
  }
}

export type SearchParams = Record<string, string | string[] | undefined>;
export const param = (sp: SearchParams, key: string): string | undefined => {
  const v = sp[key];
  const one = Array.isArray(v) ? v[0] : v;
  return one == null ? undefined : one.slice(0, 200);
};

/** The `profile` param: "all", a profile id, or the phone's own choice. */
export function profileParam(sp: SearchParams, settings: Settings, profiles: readonly { sourceId: number }[]): number | null {
  const p = param(sp, "profile");
  if (p === "all") return null;
  const id = Number(p);
  if (p && Number.isSafeInteger(id) && profiles.some((x) => x.sourceId === id)) return id;
  if (settings.profileId != null && profiles.some((x) => x.sourceId === settings.profileId)) return settings.profileId;
  return null;
}

export interface AccountSummary<T extends BalanceRow = BalanceDbRow> {
  key: string;
  label: string;
  row: T;
}

/** An account's name as the app shows it: its alias, else bank and last digits (the bank alone without any). */
export const accountLabel = (a: { bankName: string; accountLast4: string; alias?: string | null }) =>
  a.alias?.trim() || (a.accountLast4 === "WALLET" || !a.accountLast4.trim() ? a.bankName : `${a.bankName} ••${a.accountLast4}`);

/** Every account once (its newest row), currency resolved, with no scope applied. */
export function everyAccount(balances: readonly BalanceDbRow[]): AccountSummary[] {
  return netWorthAccounts(balances, [], null).map((row) => ({ key: keyFor(row.bankName, row.accountLast4), label: accountLabel(row), row }));
}

