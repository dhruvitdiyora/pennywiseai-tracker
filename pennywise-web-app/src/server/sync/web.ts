import "server-only";
import { createHash, randomUUID } from "node:crypto";
import { and, desc, eq, gt, inArray, or, sql } from "drizzle-orm";
import { D } from "@/core/decimal";
import { personKey } from "@/core/people";
import type { Db } from "../db";
import * as s from "../db/schema";
import { localDateTimeType } from "../import/parse";
import type { Tx } from "../import/store";
import type { ActivityTag } from "./activity";
import { BalanceBook } from "./balances";
import { lockUserSync } from "./devices";
import { splitTotal, withMoneyBack } from "./money-back";
import { WEB_MADE, lacksId, webIdOf, webIdPrefix } from "./projection";
import { type Valid, applyChanges, trashedRow, validate } from "./sync";
import { type SyncTable, isSyncTable } from "./tables";

/**
 * Edits made on the site (docs/sync-protocol.md, "Edits made on the site"). Each one reads the
 * rows it changes from `sync_rows` under the user's sync lock, changes them the way the phone's
 * own code would, and writes them through the same path as a push ([applyChanges]) with no
 * device and the server's time, so they reach the phone on its next pull and the pages at once.
 */

type Row = Record<string, unknown>;

/** A refused edit: [message] is for the person; [status] for the route. */
export class EditError extends Error {
  constructor(message: string, readonly status = 400) { super(message); }
}

const NOT_FOUND = () => new EditError("That isn't there any more. Reload the page.", 404);
const NOT_SYNCED = () => new EditError("This can't be changed here yet: it came from an import made before sync. Import the backup again, or pair your phone.", 409);

/** One change the site makes: as a push change, without `changedAt` (the server's now). */
export interface WebChange { tbl: SyncTable; syncId: string; op: "upsert" | "delete"; data?: Row }

/** A conflict log entry used or dismissed while writing: removed in the same transaction. */
type Extra = (tx: Tx) => Promise<void>;

/**
 * The one way the site writes: [make] reads under the user's sync lock and returns its changes,
 * which are checked with the pushes' own row checks and written as a change with no device.
 */
export async function webWrite<T>(
  db: Db, userId: string, now: Date, make: (tx: Tx) => Promise<{ changes: WebChange[]; result: T; after?: Extra }>, activity?: ActivityTag,
): Promise<T> {
  return db.transaction(async (tx) => {
    await lockUserSync(tx, userId);
    const { changes, result, after } = await make(tx);
    if (changes.length) {
      const at = now.getTime();
      const checked = changes.map((c) => validate({ ...c, changedAt: at }, at, true));
      if (checked.some((c) => typeof c === "string")) throw new EditError("That change doesn't fit. Check the fields and try again.");
      const results = await applyChanges(tx, userId, { deviceId: null, lastPullRev: Number.MAX_SAFE_INTEGER, web: true, activity },
        checked as Valid[], changes.map((c) => c.syncId), {}, now);
      if (results.some((r) => r.status !== "applied")) throw new EditError("That didn't save. Reload the page and try again.", 409);
    }
    await after?.(tx);
    return result;
  });
}

// ── Reading rows ──────────────────────────────────────────────────────────────

/** A row as stored, with its sync id. */
export interface Held { syncId: string; data: Row; deleted: boolean }

const isTrashed = (r: { deleted: boolean; data: Row | null }) => r.deleted || r.data?.isDeleted === true;

/**
 * The row the pages show as [pageId] in [tbl]: by its phone `id`, or by a site-made row's
 * [webIdOf] id. [trashed]: the trashed version (a tombstone keeping its row, or a row marked
 * deleted) instead of the live one.
 */
export async function findRow(tx: Tx | Db, userId: string, tbl: SyncTable, pageId: number, trashed = false): Promise<Held | null> {
  const r = s.syncRows;
  const prefix = webIdPrefix(pageId);
  if (!Number.isSafeInteger(pageId) || pageId === 0 || (pageId < 0 && (!prefix || !WEB_MADE.has(tbl)))) return null;
  const which = pageId > 0
    ? sql`${r.data}->>'id' = ${String(pageId)}`
    : and(sql`${r.syncId}::text like ${`${prefix}%`}`, sql`coalesce(${r.data}->>'id', '0') = '0'`);
  const rows = await tx.select({ syncId: r.syncId, data: r.data, deleted: r.deleted }).from(r)
    .where(and(eq(r.userId, userId), eq(r.tbl, tbl), sql`${r.data} is not null`, which)).orderBy(desc(r.rev));
  const hit = rows.find((x) => isTrashed(x) === trashed && (pageId > 0 || webIdOf(x.syncId) === pageId));
  return hit ? { syncId: hit.syncId, data: hit.data!, deleted: hit.deleted } : null;
}

/** [findRow], or why not: the pages show it but sync doesn't hold it (an import from before sync). */
async function mustFind(tx: Tx, userId: string, tbl: SyncTable, pageId: number, trashed = false): Promise<Held> {
  const row = await findRow(tx, userId, tbl, pageId, trashed);
  if (row) return row;
  const anyRow = await tx.select({ n: sql<number>`1` }).from(s.syncRows).where(and(eq(s.syncRows.userId, userId), eq(s.syncRows.tbl, tbl))).limit(1);
  throw anyRow.length || pageId < 0 ? NOT_FOUND() : NOT_SYNCED();
}

/** The live rows of [tbl] that [where] picks. */
async function liveRows(tx: Tx, userId: string, tbl: SyncTable, where?: ReturnType<typeof sql>): Promise<Held[]> {
  const r = s.syncRows;
  const rows = await tx.select({ syncId: r.syncId, data: r.data, deleted: r.deleted }).from(r)
    .where(and(eq(r.userId, userId), eq(r.tbl, tbl), eq(r.deleted, false), sql`${r.data} is not null`, where));
  return rows.map((x) => ({ syncId: x.syncId, data: x.data!, deleted: false }));
}

// ── Values from the browser ──────────────────────────────────────────────────

/**
 * The person's local time, for `updatedAt` and new rows, as the phone writes it
 * ("2026-12-09T14:05:30.123"). The browser sends it; one more than 15 hours from the server's
 * UTC time can't be a real time zone, so the server's UTC time is used instead.
 */
export function localNow(v: unknown, now: Date): string {
  const utc = now.toISOString().slice(0, 23);
  const r = localDateTimeType.safeParse(v);
  if (!r.success) return utc;
  const ms = Date.parse(`${r.data.slice(0, 23)}Z`);
  if (Math.abs(ms - now.getTime()) > 15 * 3600_000) return utc;
  return new Date(ms).toISOString().slice(0, 23);
}

const text = (v: unknown, max: number): string | null => {
  if (typeof v !== "string") return null;
  const t = v.replaceAll("\0", "").toWellFormed().trim();
  return t.length > max ? null : t;
};

/** The category names the user has (sync's live rows). */
async function categoryNames(tx: Tx, userId: string): Promise<Set<string>> {
  return new Set((await liveRows(tx, userId, "categories")).map((c) => c.data.name).filter((n): n is string => typeof n === "string"));
}

// ── Transactions ─────────────────────────────────────────────────────────────

export interface TransactionPatch { category?: unknown; description?: unknown; excludedFromAnalytics?: unknown }

/**
 * Changes a transaction's category, note or "exclude from analytics", as the phone's
 * `updateCategoryById`, `updateTransaction` and `setExcludedFromAnalytics` do: only those
 * fields, with `updatedAt` set to now. Nothing is written when nothing changed.
 */
export async function editTransaction(db: Db, userId: string, pageId: number, patch: TransactionPatch, local: string, now = new Date()) {
  return webWrite(db, userId, now, async (tx) => {
    const row = await mustFind(tx, userId, "transactions", pageId);
    const next: Row = { ...row.data };
    if (patch.category !== undefined) {
      const category = text(patch.category, 200);
      if (!category || !(await categoryNames(tx, userId)).has(category)) throw new EditError("Pick one of your categories.");
      next.category = category;
    }
    if (patch.description !== undefined) {
      const note = patch.description === null ? "" : text(patch.description, 2000);
      if (note === null) throw new EditError("A note can be at most 2,000 characters.");
      next.description = note === "" ? null : note;
    }
    if (patch.excludedFromAnalytics !== undefined) {
      if (typeof patch.excludedFromAnalytics !== "boolean") throw new EditError("That isn't a yes or no.");
      next.excludedFromAnalytics = patch.excludedFromAnalytics;
    }
    const changed = ["category", "description", "excludedFromAnalytics"].some((k) => (next[k] ?? null) !== (row.data[k] ?? null));
    if (!changed) return { changes: [], result: { changed: false } };
    next.updatedAt = local;
    return { changes: [{ tbl: "transactions", syncId: row.syncId, op: "upsert", data: next }], result: { changed: true } };
  });
}

/**
 * Moves a transaction to the trash: a delete, as the phone sends for its own trash, whose
 * tombstone keeps the row as `softDeleteTransaction` leaves it (so Trash can list and restore it).
 * Its account's balance gives the money back, as `deleteWithBalanceShift` does ([BalanceBook]),
 * and money back linked to it stops counting on the other side ([withMoneyBack]).
 */
export async function trashTransaction(db: Db, userId: string, pageId: number, local: string, now = new Date()) {
  return webWrite(db, userId, now, async (tx) => {
    const row = await mustFind(tx, userId, "transactions", pageId);
    const data = { ...trashedRow("transactions", row.data)!, updatedAt: local };
    const book = await BalanceBook.load(tx, userId, local);
    await book.trashed(row.syncId, row.data, data);
    const changes = await withMoneyBack(tx, userId, [{ tbl: "transactions", syncId: row.syncId, op: "delete", data }], local);
    return { changes: [...changes, ...book.changes()], result: undefined };
  });
}

/**
 * Puts a trashed transaction back, as the phone's `undoDeleteTransaction` does: not deleted, its
 * hash kept; its account's balance takes the money again (`restoreWithBalanceShift`), and its
 * money back counts again where it still fits ([withMoneyBack]). What is split with people is worked
 * out again too (`writeKeepingSplit`): a loan deleted meanwhile takes its shares with it.
 */
export async function restoreTransaction(db: Db, userId: string, pageId: number, local: string, now = new Date()) {
  return webWrite(db, userId, now, async (tx) => {
    const row = await mustFind(tx, userId, "transactions", pageId, true);
    const data = { ...row.data, ...(await splitTotal(tx, userId, row.data)), isDeleted: false, updatedAt: local };
    const book = await BalanceBook.load(tx, userId, local);
    await book.restored(row.syncId, row.data, data);
    const changes = await withMoneyBack(tx, userId, [{ tbl: "transactions", syncId: row.syncId, op: "upsert", data }], local);
    return { changes: [...changes, ...book.changes()], result: undefined };
  });
}

/** The trash: tombstones that kept their row, and rows marked deleted, newest first. */
export async function trashList(db: Db, userId: string, limit = 200) {
  const r = s.syncRows;
  const rows = await db.select({ syncId: r.syncId, data: r.data, changedAt: r.changedAt }).from(r)
    .where(and(eq(r.userId, userId), eq(r.tbl, "transactions"), sql`${r.data} is not null`,
      or(eq(r.deleted, true), sql`${r.data}->>'isDeleted' = 'true'`)))
    .orderBy(desc(r.changedAt), desc(r.rev)).limit(limit);
  return rows.map((x) => ({ id: lacksId(x.data!) ? webIdOf(x.syncId) : (x.data!.id as number), data: x.data!, deletedAt: x.changedAt }));
}

export const ADD_TYPES = ["EXPENSE", "INCOME", "CREDIT", "INVESTMENT"] as const;

export interface NewTransaction {
  amount: unknown; currency: unknown; type: unknown; merchant: unknown; category: unknown;
  dateTime: unknown; account: unknown; note: unknown;
}

/** java.time.LocalDateTime.toString(): seconds and fractions only when not zero. */
export function javaLocalDateTime(v: string): string {
  const m = /^(\d{4}-\d\d-\d\dT\d\d:\d\d)(?::(\d\d)(?:\.(\d+))?)?$/.exec(v);
  if (!m) return v;
  const [, hm, sec = "00", frac = ""] = m;
  const f = frac.replace(/0+$/, "");
  if (!f) return sec === "00" ? hm! : `${hm}:${sec}`;
  const digits = f.length <= 3 ? 3 : f.length <= 6 ? 6 : 9;
  return `${hm}:${sec}.${f.padEnd(digits, "0")}`;
}

/** AddTransactionUseCase.generateManualTransactionHash: MD5 of "MANUAL_<amount>_<merchant>_<date>". */
export const manualHash = (amount: string, merchant: string, dateTime: string) =>
  createHash("md5").update(`MANUAL_${amount}_${merchant}_${javaLocalDateTime(dateTime)}`, "utf8").digest("hex");

/** A plain positive decimal as BigDecimal(text).toString() writes it: no leading zeros, scale kept. */
export function plainAmount(v: unknown): string | null {
  if (typeof v !== "string") return null;
  const m = /^0*(\d+)(?:\.(\d{1,8}))?$/.exec(v.trim());
  if (!m) return null;
  const out = m[2] !== undefined ? `${m[1]}.${m[2]}` : m[1]!;
  return new D(out).gt(0) && out.length <= 30 ? out : null;
}

/** What the add form offers: the user's currencies, accounts and categories (from the pages' tables). */
export async function addOptions(db: Db, userId: string) {
  const [currencies, accounts, categories, info] = await Promise.all([
    db.selectDistinct({ c: s.transactions.currency }).from(s.transactions).where(eq(s.transactions.userId, userId)),
    db.selectDistinct({ bank: s.accountBalances.bankName, last4: s.accountBalances.accountLast4, currency: s.accountBalances.currency })
      .from(s.accountBalances).where(and(eq(s.accountBalances.userId, userId), eq(s.accountBalances.isArchived, false))),
    db.select({ name: s.categories.name, isIncome: s.categories.isIncome, isHidden: s.categories.isHidden, order: s.categories.displayOrder })
      .from(s.categories).where(eq(s.categories.userId, userId)),
    db.select({ settings: s.importInfo.settings }).from(s.importInfo).where(eq(s.importInfo.userId, userId)).limit(1),
  ]);
  const base = typeof info[0]?.settings.base_currency === "string" && info[0].settings.base_currency ? (info[0].settings.base_currency as string) : "INR";
  return {
    baseCurrency: base,
    currencies: [...new Set([base, ...currencies.map((c) => c.c), ...accounts.map((a) => a.currency)])].sort(),
    accounts: accounts.map((a) => ({ key: `${a.bank}_${a.last4}`, bankName: a.bank, last4: a.last4, currency: a.currency }))
      .sort((a, b) => a.key.localeCompare(b.key)),
    categories: categories.filter((c) => !c.isHidden).sort((a, b) => a.order - b.order || a.name.localeCompare(b.name))
      .map((c) => ({ name: c.name, isIncome: c.isIncome })),
  };
}

/**
 * Adds a transaction as the phone's Add screen does (AddTransactionUseCase): a manual entry
 * ("Manual Entry" bank unless an account is picked), its hash from amount, merchant and time,
 * and no phone `id`: the phone gives it one on its next pull and sends it back (protocol, Ids).
 * A picked account's balance moves as `insertTransactionWithBalance` moves it ([BalanceBook]).
 * Returns the id the pages show it under until then.
 */
export async function addTransaction(db: Db, userId: string, input: NewTransaction, local: string, now = new Date()) {
  const amount = plainAmount(input.amount);
  if (!amount) throw new EditError("Enter an amount above zero.");
  const type = ADD_TYPES.find((t) => t === input.type);
  if (!type) throw new EditError("Pick a type.");
  const dt = localDateTimeType.safeParse(input.dateTime);
  if (!dt.success) throw new EditError("Pick a date and time.");
  const dateTime = dt.data.length === 16 ? `${dt.data}:00` : dt.data;
  const note = input.note == null ? "" : text(input.note, 2000);
  if (note === null) throw new EditError("A note can be at most 2,000 characters.");
  const options = await addOptions(db, userId);
  const currency = typeof input.currency === "string" ? options.currencies.find((c) => c === input.currency) : undefined;
  if (!currency) throw new EditError("Pick one of your currencies.");
  let account: (typeof options.accounts)[number] | undefined;
  if (input.account != null && input.account !== "") {
    account = options.accounts.find((a) => a.key === input.account);
    if (!account) throw new EditError("Pick one of your accounts, or none.");
    if (account.currency !== currency) throw new EditError(`That account holds ${account.currency}. Pick ${account.currency}, or another account.`);
  }
  const syncId = randomUUID();
  return webWrite(db, userId, now, async (tx) => {
    const category = text(input.category, 200);
    if (!category || !(await categoryNames(tx, userId)).has(category)) throw new EditError("Pick one of your categories.");
    const merchant = input.merchant == null ? "" : text(input.merchant, 200);
    if (merchant === null) throw new EditError("A merchant can be at most 200 characters.");
    const merchantName = merchant || category;
    const transactionHash = manualHash(amount, merchantName, dateTime);
    const taken = await tx.select({ n: sql<number>`1` }).from(s.syncRows)
      .where(and(eq(s.syncRows.userId, userId), eq(s.syncRows.tbl, "transactions"), sql`${s.syncRows.data}->>'transactionHash' = ${transactionHash}`)).limit(1);
    if (taken.length) throw new EditError("A transaction with the same amount, merchant and time is already there.", 409);
    // The phone's TransactionEntity, every field as its backup writes it (encodeDefaults), no id.
    const data: Row = {
      amount, merchantName, category, transactionType: type, dateTime, description: note || null, smsBody: null,
      bankName: account?.bankName ?? "Manual Entry", smsSender: null, accountNumber: account?.last4 ?? null, balanceAfter: null,
      transactionHash, isRecurring: false, isDeleted: false, excludedFromAnalytics: false, createdAt: local, updatedAt: local,
      currency, fromAccount: null, toAccount: null, fromBankName: null, toBankName: null, reference: null, loanId: null,
      loanContribution: null, lentSharesTotal: null, receiptPath: null, budgetCategory: null, budgetImpactType: null,
      groupId: null, profileId: null, transferPairId: null, rewardTierId: null, rewardChannel: null, rewardExcluded: null,
      reimbursementStatus: null, reimbursedById: null, refundedTotal: null, refundLinkedTotal: null,
    };
    const book = await BalanceBook.load(tx, userId, local);
    await book.added(syncId, data, account ? [account.bankName, account.last4] : null);
    return { changes: [{ tbl: "transactions", syncId, op: "upsert", data }, ...book.changes()], result: { id: webIdOf(syncId) } };
  });
}

// ── Loans ────────────────────────────────────────────────────────────────────

/** LoanDao.settleLoans on one loan row: SETTLED with nothing left (BigDecimal.ZERO, "0"), settled and updated now. */
export const settledLoan = (data: Row, local: string): Row => ({ ...data, status: "SETTLED", remainingAmount: "0", settledAt: local, updatedAt: local });

/**
 * Settles up with a person as the phone's Settle up does (`LoansViewModel.settleUp` →
 * `LoanRepository.settleLoans`): every open loan with them is settled, and what is still unpaid is
 * forgiven. Nothing else is written, as on the phone: no repayment, no balance row, no loan
 * event; split shares and bills others paid stay. [key] is the person's page key
 * (`core/people.ts`, `personKey`: their phone id, else "~" and the loans' name).
 */
export async function settlePerson(db: Db, userId: string, key: unknown, local: string, now = new Date()) {
  if (typeof key !== "string" || key.length === 0 || key.length > 300) throw NOT_FOUND();
  return webWrite(db, userId, now, async (tx) => {
    const id = (v: unknown) => (typeof v === "number" && Number.isSafeInteger(v) ? v : null);
    const theirs = (await liveRows(tx, userId, "loans"))
      .filter((l) => personKey(id(l.data.personId), typeof l.data.personName === "string" ? l.data.personName : "") === key);
    if (theirs.length === 0) throw NOT_FOUND();
    // The phone's activeLoans: status ACTIVE (a status it doesn't know reads as ACTIVE too).
    const open = theirs.filter((l) => l.data.status !== "SETTLED");
    if (open.length === 0) throw new EditError("Nothing is open with them any more. Reload the page.", 409);
    const changes: WebChange[] = open.map((l) => ({ tbl: "loans", syncId: l.syncId, op: "upsert", data: settledLoan(l.data, local) }));
    return { changes, result: { settled: open.length } };
  });
}

/**
 * Settles one loan as the phone's `LoanRepository.settleLoan` does: SETTLED, nothing left, settled
 * and updated now, so what is still unpaid is forgiven; nothing else is written, as with
 * [settlePerson]. A loan holds every split share and bill paid for you in its currency with that
 * person, so settling the loan of one bill settles the others on it too (the page's confirm names
 * them). [seen] is the loan's `updatedAt` as the page showed it: a loan changed since is refused,
 * as is one already settled, and another user's loan isn't found.
 */
export async function settleLoan(db: Db, userId: string, pageId: number, seen: unknown, local: string, now = new Date()) {
  if (seen !== null && (typeof seen !== "string" || seen.length > 40)) throw new EditError("Reload the page and try again.");
  return webWrite(db, userId, now, async (tx) => {
    const loan = await mustFind(tx, userId, "loans", pageId);
    if (loan.data.status === "SETTLED") throw new EditError("This loan is already settled. Reload the page.", 409);
    if ((loan.data.updatedAt ?? null) !== seen) throw new EditError("This loan changed since the page was loaded. Reload the page and check it again.", 409);
    return { changes: [{ tbl: "loans", syncId: loan.syncId, op: "upsert", data: settledLoan(loan.data, local) }], result: { settled: 1 } };
  });
}

// ── Categories ───────────────────────────────────────────────────────────────

/** A category's name, colour ("#RRGGBB"; the form offers the phone's own, core/category-colors.ts) and kind. */
export interface CategoryInput { name: unknown; color: unknown; isIncome: unknown }

export function categoryFields(input: CategoryInput) {
  const name = text(input.name, 60);
  if (!name) throw new EditError("Give it a name of up to 60 characters.");
  if (typeof input.color !== "string" || !/^#[0-9A-Fa-f]{6}$/.test(input.color)) throw new EditError("Pick a colour.");
  if (typeof input.isIncome !== "boolean") throw new EditError("Pick income or expense.");
  return { name, color: input.color.toUpperCase(), isIncome: input.isIncome };
}

/** Adds a category as the phone's `createCategory` does (not built in, order 999), with no phone id yet. */
export async function addCategory(db: Db, userId: string, input: CategoryInput, local: string, now = new Date()) {
  const f = categoryFields(input);
  const syncId = randomUUID();
  return webWrite(db, userId, now, async (tx) => {
    // The phone's names are unique as typed (its index compares exactly).
    if ((await categoryNames(tx, userId)).has(f.name)) throw new EditError(`There's already a category called ${f.name}.`, 409);
    const data: Row = {
      name: f.name, color: f.color, icon: null, parentId: null, isSystem: false, systemName: null, isIncome: f.isIncome,
      isHidden: false, displayOrder: 999, createdAt: local, updatedAt: local,
    };
    return { changes: [{ tbl: "categories", syncId, op: "upsert", data }], result: { id: webIdOf(syncId) } };
  });
}

/**
 * Saves an edited category as the phone's `CategoriesViewModel.saveCategory` and
 * `CategoryRepository.updateCategory` do: a built-in keeps its income/expense kind and gets its
 * identity pinned (`systemName`); a new name moves every reference to it ([renameChanges]), each
 * changed row its own sync change.
 */
export async function editCategory(db: Db, userId: string, pageId: number, input: CategoryInput, local: string, now = new Date()) {
  const f = categoryFields(input);
  return webWrite(db, userId, now, async (tx) => categoryChanges(tx, userId, await mustFind(tx, userId, "categories", pageId), f, local));
}

/** [editCategory]'s changes for one held category row (also how the activity log undoes a category edit). */
export async function categoryChanges(tx: Tx, userId: string, row: Held, f: ReturnType<typeof categoryFields>, local: string) {
  const old = row.data;
  const oldName = typeof old.name === "string" ? old.name : "";
  if (f.name !== oldName) {
    const clash = (await liveRows(tx, userId, "categories", sql`${s.syncRows.data}->>'name' = ${f.name}`)).some((c) => c.syncId !== row.syncId);
    if (clash) throw new EditError(`There's already a category called ${f.name}.`, 409);
  }
  const isSystem = old.isSystem === true;
  const builtinKey = typeof old.systemName === "string" ? old.systemName : isSystem ? oldName : null;
  const next: Row = { ...old, name: f.name, color: f.color, isIncome: isSystem ? old.isIncome : f.isIncome, systemName: builtinKey };
  const changed = ["name", "color", "isIncome", "systemName"].some((k) => (next[k] ?? null) !== (old[k] ?? null));
  if (!changed) return { changes: [] as WebChange[], result: { changed: false, moved: 0 }, after: undefined as Extra | undefined };
  next.updatedAt = local;
  const rename = f.name !== oldName ? await renameChanges(tx, userId, oldName, f.name, local) : { changes: [], after: undefined };
  return {
    changes: [{ tbl: "categories", syncId: row.syncId, op: "upsert", data: next } as WebChange, ...rename.changes],
    result: { changed: true, moved: rename.changes.length },
    after: rename.after as Extra | undefined,
  };
}

/** BigDecimal.add: the sum at the larger of the two scales ("100.00" + "50.5" = "150.50"). */
export function addPlain(a: string, b: string): string {
  const scale = Math.max(a.split(".")[1]?.length ?? 0, b.split(".")[1]?.length ?? 0);
  return new D(a).plus(new D(b)).toFixed(scale);
}

const noMatchType = (r: Row) => r.matchType === undefined || r.matchType === null;

/**
 * Every row that names category [oldName], renamed to [newName], as the phone's
 * `CategoryDao.renameReferences` and `RuleRepository.renameCategory` do (#823): transactions'
 * category and budget category (with `updatedAt`), splits, budget allocations (an allocation
 * for [newName] already in the same budget takes the old one's amount, and the old one goes),
 * budget month snapshots, merchant mappings, recurring entries, subscriptions and rules.
 * Trashed transactions are renamed in their tombstones too, without a new rev: the phone only
 * learns of them if one is put back.
 */
async function renameChanges(tx: Tx, userId: string, oldName: string, newName: string, local: string): Promise<{ changes: WebChange[]; after: Extra }> {
  const out: WebChange[] = [];
  const up = (tbl: SyncTable, row: Held, data: Row) => out.push({ tbl, syncId: row.syncId, op: "upsert", data });
  const field = (name: string) => sql`${s.syncRows.data}->>${name} = ${oldName}`;

  for (const t of await liveRows(tx, userId, "transactions", or(field("category"), field("budgetCategory")))) {
    const d = { ...t.data };
    if (d.category === oldName) d.category = newName;
    if (d.budgetCategory === oldName) d.budgetCategory = newName;
    d.updatedAt = local;
    up("transactions", t, d);
  }
  for (const tbl of ["transaction_splits", "merchant_mappings", "recurring_transactions", "subscriptions"] as const) {
    for (const r of await liveRows(tx, userId, tbl, field("category"))) up(tbl, r, { ...r.data, category: newName });
  }
  for (const r of await liveRows(tx, userId, "budget_category_month_snapshots", field("categoryName"))) {
    if (noMatchType(r.data)) up("budget_category_month_snapshots", r, { ...r.data, categoryName: newName });
  }
  const allocations = (await liveRows(tx, userId, "budget_categories", or(field("categoryName"), sql`${s.syncRows.data}->>'categoryName' = ${newName}`)))
    .filter((r) => noMatchType(r.data));
  for (const old of allocations.filter((r) => r.data.categoryName === oldName)) {
    const existing = allocations.find((r) => r.data.categoryName === newName && r.data.budgetId === old.data.budgetId);
    if (existing) {
      const amount = addPlain(String(existing.data.budgetAmount ?? "0"), String(old.data.budgetAmount ?? "0"));
      up("budget_categories", existing, { ...existing.data, budgetAmount: amount });
      out.push({ tbl: "budget_categories", syncId: old.syncId, op: "delete" });
    } else {
      up("budget_categories", old, { ...old.data, categoryName: newName });
    }
  }
  for (const r of await liveRows(tx, userId, "rules")) {
    const renamed = renamedRule(r.data, oldName, newName);
    if (renamed) up("rules", r, renamed);
  }

  const after: Extra = async (t) => {
    const r = s.syncRows;
    const trashed = await t.select({ syncId: r.syncId, data: r.data }).from(r)
      .where(and(eq(r.userId, userId), eq(r.tbl, "transactions"), eq(r.deleted, true), or(field("category"), field("budgetCategory"))));
    for (const row of trashed) {
      const d = { ...row.data! };
      if (d.category === oldName) d.category = newName;
      if (d.budgetCategory === oldName) d.budgetCategory = newName;
      await t.update(r).set({ data: d }).where(and(eq(r.userId, userId), eq(r.tbl, "transactions"), eq(r.syncId, row.syncId)));
    }
  };
  return { changes: out, after };
}

/**
 * TransactionRule.withCategoryRenamed on a rule row: its conditions on the category (any case)
 * and its "set category" actions move to the new name. The JSON keeps its shape. Null when
 * nothing changes.
 */
export function renamedRule(rule: Row, oldName: string, newName: string): Row | null {
  const parse = (v: unknown): Row[] | null => {
    if (typeof v !== "string") return null;
    try { const x = JSON.parse(v) as unknown; return Array.isArray(x) ? (x as Row[]) : null; } catch { return null; }
  };
  const conditions = parse(rule.conditions);
  const actions = parse(rule.actions);
  let changed = false;
  const lower = oldName.toLowerCase();
  const c2 = conditions?.map((c) => {
    if (c.field === "CATEGORY" && typeof c.value === "string" && c.value.toLowerCase() === lower && c.value !== newName) { changed = true; return { ...c, value: newName }; }
    return c;
  });
  const a2 = actions?.map((a) => {
    if (a.field === "CATEGORY" && a.actionType === "SET" && a.value === oldName && oldName !== newName) { changed = true; return { ...a, value: newName }; }
    return a;
  });
  if (!changed) return null;
  return { ...rule, ...(c2 ? { conditions: JSON.stringify(c2) } : {}), ...(a2 ? { actions: JSON.stringify(a2) } : {}) };
}

// ── Conflicts ────────────────────────────────────────────────────────────────

export const CONFLICT_DAYS = 30;

/** The losing versions of the last 30 days, newest first, each with the version that won. */
export async function conflictList(db: Db, userId: string, now = new Date()) {
  const c = s.syncConflicts;
  const since = new Date(now.getTime() - CONFLICT_DAYS * 24 * 3600_000);
  const lost = await db.select({
    id: c.id, tbl: c.tbl, syncId: c.syncId, data: c.data, deleted: c.deleted, changedAt: c.changedAt, deviceId: c.deviceId,
    lostAt: c.lostAt, device: s.syncDevices.name,
  }).from(c).leftJoin(s.syncDevices, eq(s.syncDevices.id, c.deviceId))
    .where(and(eq(c.userId, userId), gt(c.lostAt, since))).orderBy(desc(c.lostAt), desc(c.id)).limit(200);
  const ids = [...new Set(lost.map((l) => l.syncId))];
  const current = ids.length
    ? await db.select({ tbl: s.syncRows.tbl, syncId: s.syncRows.syncId, data: s.syncRows.data, deleted: s.syncRows.deleted, deviceId: s.syncRows.deviceId,
      changedAt: s.syncRows.changedAt, device: s.syncDevices.name })
      .from(s.syncRows).leftJoin(s.syncDevices, eq(s.syncDevices.id, s.syncRows.deviceId))
      .where(and(eq(s.syncRows.userId, userId), inArray(s.syncRows.syncId, ids)))
    : [];
  const now_ = new Map(current.map((r) => [`${r.tbl}/${r.syncId}`, r]));
  return lost.map((l) => ({ ...l, current: now_.get(`${l.tbl}/${l.syncId}`) ?? null }));
}

/** How many conflicts the last 30 days left (for the link on Settings → Phone). */
export async function conflictCount(db: Db, userId: string, now = new Date()) {
  const c = s.syncConflicts;
  const [{ n }] = (await db.select({ n: sql<number>`count(*)`.mapWith(Number) }).from(c)
    .where(and(eq(c.userId, userId), gt(c.lostAt, new Date(now.getTime() - CONFLICT_DAYS * 24 * 3600_000))))) as [{ n: number }];
  return n;
}

/**
 * "Use this version": the losing version is written again as a change made now on the site, and
 * leaves the log. It can trash or restore a transaction, and holds the money-back totals of its
 * own time, so those are worked out again ([withMoneyBack]).
 */
export async function useConflict(db: Db, userId: string, id: number, now = new Date(), local = localNow(null, now)) {
  return webWrite(db, userId, now, async (tx) => {
    const [lost] = await tx.select().from(s.syncConflicts).where(and(eq(s.syncConflicts.id, id), eq(s.syncConflicts.userId, userId))).limit(1);
    if (!lost || !isSyncTable(lost.tbl)) throw NOT_FOUND();
    const tbl = lost.tbl;
    const change: WebChange = lost.deleted || !lost.data
      ? { tbl, syncId: lost.syncId, op: "delete", ...(tbl === "transactions" && lost.data ? { data: lost.data } : {}) }
      : { tbl, syncId: lost.syncId, op: "upsert", data: lost.data };
    return {
      changes: tbl === "transactions" || tbl === "refund_links" ? await withMoneyBack(tx, userId, [change], local) : [change],
      result: undefined,
      after: async (t) => { await t.delete(s.syncConflicts).where(and(eq(s.syncConflicts.id, id), eq(s.syncConflicts.userId, userId))); },
    };
  });
}

/** "Dismiss": the losing version leaves the log; nothing else changes. */
export async function dismissConflict(db: Db, userId: string, id: number) {
  const gone = await db.delete(s.syncConflicts).where(and(eq(s.syncConflicts.id, id), eq(s.syncConflicts.userId, userId))).returning({ id: s.syncConflicts.id });
  if (!gone.length) throw NOT_FOUND();
}
