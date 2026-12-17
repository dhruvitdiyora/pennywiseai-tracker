import { z } from "zod";

/**
 * Reads a PennyWise backup into the rows we store, and nothing else (docs/import.md).
 *
 * Follows the app's contract (docs/backup-format.md there): a missing key, or a null where
 * the field has a default, takes the default; unknown keys are ignored. zod objects strip
 * every key they don't name, so this file is the allowlist: SMS text never gets past it.
 */

export class BackupError extends Error {}

const FORMAT_PREFIX = "PennyWise Backup v1";
const NAME = "That isn't a Kharcha Paani backup file.";

// Postgres text can't hold NUL or half of a surrogate pair.
const clean = (s: string) => s.replaceAll("\0", "").toWellFormed();
const str = z.string().transform(clean);
const id = z.number().int().refine(Number.isSafeInteger);
const int32 = z.number().int().min(-2147483648).max(2147483647);

/** A plain decimal string, kept as text so no digit is lost. Older files may hold a number. */
const decimal = z
  .union([z.string(), z.number().transform(String)])
  .pipe(z.string().max(60).regex(/^-?\d+(\.\d+)?$/));

const DATE_TIME = /^(\d{4})-(\d\d)-(\d\d)T(\d\d):(\d\d)(?::(\d\d)(?:\.(\d{1,9}))?)?$/;

/** ISO local date-time. Digits past a microsecond are cut: Postgres would round them, perhaps into tomorrow. */
const localDateTime = z.string().transform((s, ctx) => {
  const m = DATE_TIME.exec(s);
  if (m) {
    const [, y, mo, d, h, mi, sec = "00", frac = ""] = m;
    const iso = `${y}-${mo}-${d}T${h}:${mi}:${sec}`;
    const date = new Date(`${iso}Z`);
    if (+y! > 0 && !Number.isNaN(+date) && date.toISOString().startsWith(iso)) {
      const kept = frac.slice(0, 6);
      return kept ? `${iso}.${kept}` : iso;
    }
  }
  ctx.addIssue({ code: "custom", message: "not a local date-time" });
  return z.NEVER;
});

const nullToMissing = (v: unknown) => v ?? undefined;
/** A field with a default. */
const def = <T extends z.ZodType>(type: T, value: z.output<T>) =>
  z.preprocess(nullToMissing, z.union([z.undefined().transform(() => value as z.output<T>), type])).optional().transform((v) => v ?? (value as z.output<T>));
/** A nullable field: missing means null. */
const opt = <T extends z.ZodType>(type: T) =>
  z.preprocess(nullToMissing, type.optional()).optional().transform((v) => (v ?? null) as z.output<T> | null);
/** A nullable enum: a value from a newer app reads as null, as `coerceInputValues` does. */
const optEnum = <const T extends readonly [string, ...string[]]>(values: T) =>
  z.unknown().optional().transform((v) => (values.includes(v as string) ? (v as T[number]) : null));

const TRANSACTION_TYPES = ["INCOME", "EXPENSE", "CREDIT", "TRANSFER", "INVESTMENT"] as const;

const transaction = z.object({
  id, amount: decimal, merchantName: str, category: str,
  transactionType: z.enum(TRANSACTION_TYPES), dateTime: localDateTime,
  transactionHash: def(str, ""), currency: def(str, "INR"),
  description: opt(str), bankName: opt(str), accountNumber: opt(str), balanceAfter: opt(decimal),
  isRecurring: def(z.boolean(), false), isDeleted: def(z.boolean(), false),
  excludedFromAnalytics: def(z.boolean(), false), updatedAt: opt(localDateTime),
  fromAccount: opt(str), toAccount: opt(str), fromBankName: opt(str), toBankName: opt(str),
  reference: opt(str), loanId: opt(id), loanContribution: opt(decimal), lentSharesTotal: opt(decimal),
  budgetCategory: opt(str), budgetImpactType: optEnum(["DEDUCT_SPENT", "ADD_TO_LIMIT"]),
  groupId: opt(id), profileId: opt(id), transferPairId: opt(str),
  refundedTotal: opt(decimal), refundLinkedTotal: opt(decimal),
  reimbursementStatus: optEnum(["PENDING", "REIMBURSED"]),
});

const split = z.object({ id, transactionId: id, category: str, amount: decimal });
const group = z.object({ id, name: str, note: opt(str) });
const category = z.object({
  id, name: str, color: str, icon: opt(str), parentId: opt(id), isSystem: def(z.boolean(), false),
  systemName: opt(str), isIncome: def(z.boolean(), false), isHidden: def(z.boolean(), false),
  displayOrder: def(int32, 999),
});
const tag = z.object({ id, name: str });
const tagRef = z.object({ transactionId: id, tagId: id });
const balance = z.object({
  id, bankName: str, accountLast4: str, balance: decimal, timestamp: localDateTime,
  transactionId: opt(id), creditLimit: opt(decimal), isCreditCard: def(z.boolean(), false),
  sourceType: opt(str), accountType: opt(str), currency: def(str, "INR"), statementDay: opt(int32),
  profileId: def(id, 1), alias: opt(str), lowBalanceThreshold: opt(decimal), cardDueDay: opt(int32),
  cardBillAmount: opt(decimal), cardBillAsOf: opt(localDateTime), includeInNetWorth: def(z.boolean(), true),
  isHidden: def(z.boolean(), false), isArchived: def(z.boolean(), false), accountGroup: opt(str),
  accountIcon: opt(str), accountNote: opt(str),
});
const card = z.object({
  id, cardLast4: str, cardType: z.enum(["DEBIT", "CREDIT"]), bankName: str, accountLast4: opt(str),
  nickname: opt(str), isActive: def(z.boolean(), true), currency: def(str, "INR"),
});
const profile = z.object({ id, name: str, colorHex: str, sortOrder: def(int32, 0) });
const alias = z.object({ merchantName: str, alias: str });
const rate = z.object({
  id, fromCurrency: str, toCurrency: str, rate: decimal, updatedAt: localDateTime,
  isCustomRate: def(z.boolean(), false),
});
const loanShare = z.object({ id, transactionId: id, loanId: id, amount: decimal });
const loan = z.object({
  id, direction: z.enum(["LENT", "BORROWED"]), originalAmount: decimal, remainingAmount: decimal,
  currency: def(str, "INR"), status: z.enum(["ACTIVE", "SETTLED"]).catch("ACTIVE"), settledAt: opt(localDateTime),
});

/** Settings the figures and looks depend on, by their key in the app. Null = the app's default. */
const SETTINGS = {
  booleans: ["count_credit_as_expense", "count_lent_borrowed_in_net_worth", "unified_currency_mode", "dark_theme_enabled"],
  ints: ["budget_cycle_start_day"],
  longs: ["selected_profile_id"],
  strings: ["base_currency", "display_currency"],
} as const;
const SETTING_TYPE = { booleans: z.boolean(), ints: int32, longs: id, strings: str } as const;

type Obj = Record<string, unknown>;
const isObj = (v: unknown): v is Obj => typeof v === "object" && v !== null && !Array.isArray(v);
const child = (o: Obj, key: string): Obj => (isObj(o[key]) ? (o[key] as Obj) : {});

export interface Count { stored: number; skipped: number }

/**
 * The settings the figures follow, from a backup's `preferences` (or a synced preferences row,
 * which has the same shape), keyed by the app's key. A key that is missing or of the wrong type
 * is left out, so the app's default applies.
 */
export function readPreferences(preferences: unknown): Record<string, unknown> {
  const prefs = isObj(preferences) ? preferences : {};
  const settings = child(prefs, "settings");
  const kept: Record<string, unknown> = {};
  for (const kind of Object.keys(SETTINGS) as (keyof typeof SETTINGS)[]) {
    for (const key of SETTINGS[kind]) {
      const r = SETTING_TYPE[kind].safeParse(child(settings, kind)[key]);
      if (r.success) kept[key] = r.data;
    }
  }
  const ignored = z.array(str).safeParse(child(prefs, "app").ignored_accounts);
  kept.ignored_accounts = ignored.success ? ignored.data : [];
  return kept;
}

/**
 * The part of `preferences` the site keeps, in the backup's shape: only [SETTINGS] and
 * `app.ignored_accounts`. A synced preferences row is stored as this, so nothing device-local is kept.
 */
export function keptPreferences(preferences: unknown) {
  const kept = readPreferences(preferences);
  const settings: Record<keyof typeof SETTINGS, Record<string, unknown>> = { booleans: {}, ints: {}, longs: {}, strings: {} };
  for (const kind of Object.keys(SETTINGS) as (keyof typeof SETTINGS)[]) {
    for (const key of SETTINGS[kind]) if (key in kept) settings[kind][key] = kept[key];
  }
  return { settings, app: { ignored_accounts: kept.ignored_accounts as string[] } };
}

/** Each stored table's row type, by the phone's table name. A synced row of one of these tables must pass it. */
export const ROW_TYPES = {
  transactions: transaction, transaction_splits: split, transaction_groups: group, categories: category,
  tags: tag, transaction_tag_cross_refs: tagRef, account_balances: balance, cards: card, profiles: profile,
  merchant_aliases: alias, exchange_rates: rate, loans: loan, loan_shares: loanShare,
} as const;
export type StoredTable = keyof typeof ROW_TYPES;
/** An ISO local date-time, as the backup writes them. */
export const localDateTimeType = localDateTime;
export type RowOf<T extends StoredTable> = z.output<(typeof ROW_TYPES)[T]>;

/** A backup file's text, read as JSON. */
export function backupJson(json: string): unknown {
  try {
    return JSON.parse(json.replace(/^﻿/, ""));
  } catch {
    // Never pass the parser's message on: it quotes the file.
    throw new BackupError(NAME);
  }
}

export function parseBackup(json: string) {
  return parseBackupValue(backupJson(json));
}

/** [parseBackup], from the file already read as JSON. */
export function parseBackupValue(root: unknown) {
  if (!isObj(root)) throw new BackupError(NAME);
  const format = root._format;
  if (typeof format !== "string" || !/^PennyWise Backup v\d/.test(format)) throw new BackupError(NAME);
  if (!/^PennyWise Backup v1(?!\d)/.test(format) || !format.startsWith(FORMAT_PREFIX)) {
    throw new BackupError("This backup is from a newer Kharcha Paani than this site understands.");
  }
  if (!isObj(root.database)) throw new BackupError("This backup has no data in it.");
  const database = root.database;

  const counts: Record<string, Count> = {};
  function rows<T extends z.ZodType>(name: string, type: T, key: (row: z.output<T>) => unknown, keep: (row: z.output<T>) => boolean = () => true) {
    const source = database[name] ?? [];
    if (!Array.isArray(source)) throw new BackupError("This backup is damaged.");
    const seen = new Set<unknown>();
    const out: z.output<T>[] = [];
    for (const raw of source) {
      const r = type.safeParse(raw);
      if (!r.success || seen.has(key(r.data)) || !keep(r.data)) continue;
      seen.add(key(r.data));
      out.push(r.data);
    }
    counts[name] = { stored: out.length, skipped: source.length - out.length };
    return out;
  }
  const byId = (r: { id: number }) => r.id;

  const transactions = rows("transactions", transaction, byId);
  const transactionIds = new Set(transactions.map(byId));
  const tags = rows("tags", tag, byId);
  const tagIds = new Set(tags.map(byId));
  const loans = rows("loans", loan, byId);
  const loanIds = new Set(loans.map(byId));

  const kept = readPreferences(root.preferences);

  const metadata = child(root, "metadata");
  const created = localDateTime.safeParse(root._created);
  const version = str.safeParse(metadata.app_version);
  const dbVersion = int32.safeParse(metadata.database_version);

  return {
    format: clean(format).slice(0, 60),
    created: created.success ? created.data : null,
    appVersion: version.success ? version.data.slice(0, 60) : "",
    databaseVersion: dbVersion.success ? dbVersion.data : 0,
    settings: kept,
    counts,
    transactions,
    splits: rows("transaction_splits", split, byId, (r) => transactionIds.has(r.transactionId)),
    groups: rows("transaction_groups", group, byId),
    categories: rows("categories", category, byId),
    tags,
    transactionTags: rows("transaction_tag_cross_refs", tagRef, (r) => `${r.transactionId}:${r.tagId}`,
      (r) => transactionIds.has(r.transactionId) && tagIds.has(r.tagId)),
    balances: rows("account_balances", balance, byId),
    cards: rows("cards", card, byId),
    profiles: rows("profiles", profile, byId),
    aliases: rows("merchant_aliases", alias, (r) => r.merchantName),
    rates: rows("exchange_rates", rate, byId),
    loans,
    loanShares: rows("loan_shares", loanShare, byId, (r) => transactionIds.has(r.transactionId) && loanIds.has(r.loanId)),
  };
}

export type ParsedBackup = ReturnType<typeof parseBackup>;
