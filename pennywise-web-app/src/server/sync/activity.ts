import "server-only";
import { and, getTableColumns, desc, eq, gt, inArray, isNull, lt, notInArray, sql } from "drizzle-orm";
import type { Db } from "../db";
import * as s from "../db/schema";
import type { Tx } from "../import/store";
import { webIdOf } from "./projection";
import type { SyncTable } from "./tables";

/**
 * The activity log (docs/activity-log-plan.md): one entry per thing a person did, written by
 * `applyChanges` in the same transaction as the change, so only writes that won and changed
 * something are logged, and a batch sent again (which writes nothing) logs nothing.
 */

type Row = Record<string, unknown>;

/** One written row, as `applyChanges` saw it before the batch and as it is now. */
export interface Logged { tbl: SyncTable; syncId: string; before: { deleted: boolean; data: Row | null } | null; after: { deleted: boolean; data: Row | null } }

/** What a write tells the log about itself: the entry it undoes, and who asked when that isn't the writer. */
export interface ActivityTag { undoOf?: number; by?: { deviceId: string; deviceName: string } }

/** Who wrote: the writer `applyChanges` got (its activity fields only). */
interface Author { deviceId: string | null; name?: string; firstSync?: boolean; activity?: ActivityTag }

export type Kind = "add" | "change" | "delete" | "bulk";
export type Action = "added" | "changed" | "trashed" | "restored" | "deleted" | "synced" | "imported";

/** Kept this long, then cleared in the per-user housekeeping. */
export const KEEP_DAYS = 365;
/** A push that would list more entries than this is summed up in one line. */
export const BULK_ENTRIES = 100;
/** A device's bulk lines within this long are one line (a first sync comes in several batches). */
const BULK_MERGE_MS = 30 * 60_000;
const DAY = 24 * 3600_000;

/** The tables a person knows: each of their rows is an entry. Every other table only follows. */
const LISTED = new Set<string>([
  "transactions", "categories", "loans", "people", "budgets", "goals", "subscriptions", "tags", "rules",
  "recurring_transactions", "people_groups", "cards", "account_balances",
]);

/** Bookkeeping fields: never shown as a change, and a change of only these isn't an entry. */
const QUIET = new Set(["updatedAt", "createdAt", "transactionHash", "refundedTotal", "refundLinkedTotal", "lentSharesTotal", "isDeleted", "id", "smsBody", "smsSender", "balanceAfter"]);
/** The fields a category rename rewrites on other rows. */
const RENAME_FIELDS = new Set(["category", "budgetCategory", "categoryName", "conditions", "actions", "budgetAmount", "updatedAt"]);
/** Text longer than this isn't copied into the log (notes are at most 2,000 characters). */
const MAX_TEXT = 2000;

const str = (v: unknown) => (typeof v === "string" ? v : "");
const isTrashed = (x: { deleted: boolean; data: Row | null } | null) => !!x && (x.deleted || x.data?.isDeleted === true);
const isLive = (x: { deleted: boolean; data: Row | null } | null) => !!x && !x.deleted && !!x.data && x.data.isDeleted !== true;
const same = (a: unknown, b: unknown) => JSON.stringify(a ?? null) === JSON.stringify(b ?? null);

/** A value safe to keep: no SMS text, nothing huge. */
function keep(v: unknown): unknown {
  if (typeof v === "string") return v.length > MAX_TEXT ? null : v;
  if (v && typeof v === "object") return JSON.stringify(v).length > MAX_TEXT ? null : v;
  return v ?? null;
}

/** The fields that differ, before and after, bookkeeping left out. */
export function changedFields(before: Row | null, after: Row | null): Record<string, [unknown, unknown]> {
  const out: Record<string, [unknown, unknown]> = {};
  for (const k of new Set([...Object.keys(before ?? {}), ...Object.keys(after ?? {})])) {
    if (QUIET.has(k) || same(before?.[k], after?.[k])) continue;
    out[k] = [keep(before?.[k]), keep(after?.[k])];
  }
  return out;
}

/** What a person calls the row. */
export function labelOf(tbl: string, d: Row | null): string {
  if (!d) return "";
  if (tbl === "transactions" || tbl === "subscriptions") return str(d.merchantName);
  if (tbl === "loans") return str(d.personName) || str(d.note);
  if (tbl === "account_balances") return [str(d.bankName), str(d.accountLast4)].filter(Boolean).join(" ");
  if (tbl === "cards") return [str(d.bankName), str(d.cardLast4) || str(d.lastFourDigits)].filter(Boolean).join(" ");
  return str(d.name) || str(d.merchantName) || str(d.title);
}

/** A transaction's own facts for the list: amount with its currency, type, category, date. */
function txInfo(d: Row | null): Row {
  if (!d) return {};
  return { amount: keep(d.amount), currency: str(d.currency) || "INR", type: str(d.transactionType), category: str(d.category), dateTime: str(d.dateTime) };
}

export interface NewEntry {
  kind: Kind; action: Action; tbl: string; syncId: string | null; label: string; fromSms: boolean; info: Row;
}

/**
 * The entries one write makes, before followers are folded in. Rows that only follow (balances,
 * money-back totals, the rows a rename rewrites, other tables) give none; the count of them goes
 * on the lead entry when there is just one.
 */
export function entriesOf(logged: Logged[], newAccounts: Set<string> = new Set()): NewEntry[] {
  const out: NewEntry[] = [];
  let followers = 0;
  const renames = logged.some((l) => l.tbl === "categories" && isLive(l.before) && isLive(l.after) && l.before!.data!.name !== l.after.data!.name);
  const seenAccounts = new Set<string>();
  for (const l of logged) {
    const before = l.before, after = l.after;
    const b = before?.data ?? null, a = after.data;
    if (!LISTED.has(l.tbl)) { followers++; continue; }
    if (l.tbl === "account_balances") {
      // Only a new account is an entry; balance moves follow their transactions.
      const key = `${str(a?.bankName)}\u0000${str(a?.accountLast4)}`;
      if (!before && a && newAccounts.has(key) && !seenAccounts.has(key)) {
        seenAccounts.add(key);
        out.push({ kind: "add", action: "added", tbl: l.tbl, syncId: l.syncId, label: labelOf(l.tbl, a), fromSms: false, info: { currency: str(a.currency), accountType: str(a.accountType) } });
      } else followers++;
      continue;
    }
    const tx = l.tbl === "transactions";
    const wasLive = isLive(before), nowLive = isLive(after);
    if (!wasLive && nowLive) {
      const restored = tx && isTrashed(before);
      const fromSms = tx && !restored && (str(a!.smsBody) !== "" || str(a!.smsSender) !== "");
      out.push({ kind: "add", action: restored ? "restored" : "added", tbl: l.tbl, syncId: l.syncId, label: labelOf(l.tbl, a), fromSms, info: tx ? txInfo(a) : {} });
    } else if (wasLive && !nowLive) {
      const kept = tx && isTrashed(after) && !!a;
      out.push({ kind: "delete", action: kept ? "trashed" : "deleted", tbl: l.tbl, syncId: l.syncId, label: labelOf(l.tbl, b), fromSms: false, info: tx ? txInfo(b) : {} });
    } else if (wasLive && nowLive) {
      const fields = changedFields(b, a);
      const names = Object.keys(fields);
      if (!names.length) { followers++; continue; }
      if (renames && l.tbl !== "categories" && Object.keys(changedFieldsAll(b, a)).every((k) => RENAME_FIELDS.has(k))) { followers++; continue; }
      out.push({ kind: "change", action: "changed", tbl: l.tbl, syncId: l.syncId, label: labelOf(l.tbl, a) || labelOf(l.tbl, b), fromSms: false, info: { ...(tx ? txInfo(a) : {}), fields } });
    } else followers++; // a trashed row changed in the trash, or a delete of what was already gone
  }
  if (out.length === 1 && followers > 0) out[0]!.info = { ...out[0]!.info, followers };
  return out;
}

/** Every differing field, bookkeeping included. */
function changedFieldsAll(before: Row | null, after: Row | null) {
  const out: Record<string, true> = {};
  for (const k of new Set([...Object.keys(before ?? {}), ...Object.keys(after ?? {})])) if (!same(before?.[k], after?.[k])) out[k] = true;
  return out;
}

/** Accounts ("bank\0last4") that the write starts: no balance row of theirs outside this write. */
async function newAccountsIn(tx: Tx, userId: string, logged: Logged[]): Promise<Set<string>> {
  const fresh = logged.filter((l) => l.tbl === "account_balances" && !l.before && l.after.data);
  const out = new Set<string>();
  if (!fresh.length) return out;
  const ids = logged.filter((l) => l.tbl === "account_balances").map((l) => l.syncId);
  for (const l of fresh) {
    const bank = str(l.after.data!.bankName), last4 = str(l.after.data!.accountLast4);
    const key = `${bank}\u0000${last4}`;
    if (out.has(key)) continue;
    const r = s.syncRows;
    const other = await tx.select({ n: sql<number>`1` }).from(r).where(and(eq(r.userId, userId), eq(r.tbl, "account_balances"),
      sql`${r.data}->>'bankName' = ${bank}`, sql`${r.data}->>'accountLast4' = ${last4}`, notInArray(r.syncId, ids))).limit(1);
    if (!other.length) out.add(key);
  }
  return out;
}

/**
 * Logs one write (inside its transaction). A device's first sync, or a push that would list more
 * than [BULK_ENTRIES] entries, adds to one summary line per device instead. An undo links its
 * entry and the one it undid.
 */
export async function recordActivity(tx: Tx, userId: string, writer: Author, logged: Logged[], now: Date) {
  const a = s.activityEntries;
  await tx.delete(a).where(and(eq(a.userId, userId), lt(a.at, new Date(now.getTime() - KEEP_DAYS * DAY))));
  if (!logged.length) return;
  const by = writer.activity?.by ?? (writer.deviceId ? { deviceId: writer.deviceId, deviceName: writer.name ?? "Phone" } : null);
  const entries = entriesOf(logged, await newAccountsIn(tx, userId, logged));

  if (writer.deviceId && !writer.activity && (writer.firstSync || entries.length > BULK_ENTRIES)) {
    const transactions = logged.filter((l) => l.tbl === "transactions").length;
    const [last] = await tx.select({ id: a.id, info: a.info }).from(a)
      .where(and(eq(a.userId, userId), eq(a.kind, "bulk"), eq(a.action, "synced"), eq(a.deviceId, writer.deviceId), gt(a.at, new Date(now.getTime() - BULK_MERGE_MS))))
      .orderBy(desc(a.id)).limit(1);
    if (last) {
      const n = (k: string) => (typeof last.info[k] === "number" ? (last.info[k] as number) : 0);
      await tx.update(a).set({ at: now, info: { ...last.info, rows: n("rows") + logged.length, transactions: n("transactions") + transactions, first: last.info.first === true || !!writer.firstSync } })
        .where(eq(a.id, last.id));
    } else {
      await tx.insert(a).values({ userId, at: now, deviceId: by?.deviceId ?? null, deviceName: by?.deviceName ?? null, kind: "bulk", action: "synced", tbl: "sync", syncId: null,
        label: "", info: { rows: logged.length, transactions, first: !!writer.firstSync } });
    }
    return;
  }
  if (!entries.length) return;

  const undoOf = writer.activity?.undoOf;
  let lead = -1;
  if (undoOf !== undefined) {
    const [undone] = await tx.select({ syncId: a.syncId }).from(a).where(and(eq(a.id, undoOf), eq(a.userId, userId))).limit(1);
    lead = Math.max(0, entries.findIndex((e) => e.syncId === undone?.syncId));
  }
  const ids = await tx.insert(a).values(entries.map((e, i) => ({
    userId, at: now, deviceId: by?.deviceId ?? null, deviceName: by?.deviceName ?? null, kind: e.kind, action: e.action, tbl: e.tbl, syncId: e.syncId,
    label: e.label, fromSms: e.fromSms, info: e.info, undoOf: i === lead ? undoOf : null,
  }))).returning({ id: a.id });
  if (undoOf !== undefined) await tx.update(a).set({ undoneBy: ids[lead]!.id }).where(and(eq(a.id, undoOf), eq(a.userId, userId)));
}

/** One summary line for a backup import (or a fresh start): entries before it can't be undone any more. */
export async function recordImport(tx: Tx, userId: string, counts: { transactions: number; rows: number }, now: Date) {
  await tx.insert(s.activityEntries).values({ userId, at: now, kind: "bulk", action: "imported", tbl: "backup", syncId: null, label: "", info: counts });
}

/** "Delete my data": the log goes with it. */
export async function clearActivity(tx: Tx, userId: string) {
  await tx.delete(s.activityEntries).where(eq(s.activityEntries.userId, userId));
}

// ── Reading ──────────────────────────────────────────────────────────────────

export const KINDS = ["add", "change", "delete"] as const;
export interface ActivityFilter {
  /** A device id, or "web" for the site (and imports). */
  device?: string | null;
  kind?: (typeof KINDS)[number] | null;
  hideSms?: boolean;
  tbl?: string | null;
  syncId?: string | null;
  /** Entries older than this id (the next page). */
  before?: number | null;
  limit?: number;
}

/** Fields of a transaction change that undo can put back; the rest move balances, so they are view only for now. */
export const UNDO_TX_FIELDS = new Set(["category", "description", "excludedFromAnalytics", "merchantName"]);
export const UNDO_CATEGORY_FIELDS = new Set(["name", "color", "isIncome", "systemName"]);
export const UNDO_LOAN_FIELDS = new Set(["status", "remainingAmount", "settledAt"]);

/** Whether an entry can be undone at all (the checks against the row as it is now come at undo time), or why not. */
export function undoable(e: { kind: string; action: string; tbl: string; info: Row; undoOf: number | null }): { ok: true } | { ok: false; reason: string } {
  if (e.kind === "bulk") return { ok: false, reason: "A sync or an import is a summary; its changes can't be undone one by one." };
  if (e.undoOf !== null) return { ok: false, reason: "This undid another change: use Redo on that one." };
  const fields = Object.keys((e.info.fields ?? {}) as Row);
  if (e.tbl === "transactions") {
    if (e.action === "added" || e.action === "restored" || e.action === "trashed") return { ok: true };
    if (e.action === "changed") {
      const other = fields.filter((f) => !UNDO_TX_FIELDS.has(f));
      return other.length === 0 ? { ok: true } : { ok: false, reason: "Changes to the amount, type, account, date or currency can't be undone here yet: the account balance would have to move too." };
    }
    return { ok: false, reason: "It was deleted for good, so there is nothing to put back." };
  }
  if (e.tbl === "categories" && e.action === "changed") {
    return fields.every((f) => UNDO_CATEGORY_FIELDS.has(f)) ? { ok: true } : { ok: false, reason: "Only a category's name, colour and kind can be changed back here." };
  }
  if (e.tbl === "loans" && e.action === "changed" && fields.length && fields.every((f) => UNDO_LOAN_FIELDS.has(f))) return { ok: true };
  return { ok: false, reason: "This kind of change can't be undone here yet. Change it back on your phone." };
}

export type UndoState = "available" | "undone" | "none";

export interface ActivityItem {
  id: number; at: string; deviceId: string | null; deviceName: string | null; kind: Kind; action: Action; tbl: string; syncId: string | null;
  label: string; fromSms: boolean; info: Row; undoOf: number | null; undoneBy: number | null;
  /** Undo offered, Redo offered (it was undone), or neither (with [reason]). */
  undo: UndoState; reason?: string;
  /** Undone now (whatever it offers): undoneBy is set and that undo wasn't itself undone. */
  undone: boolean;
  /** The transaction's page id now ([webIdOf] for a site-made one), and whether it is in the trash; null when gone. */
  row: { pageId: number; trashed: boolean } | null;
}

/** The newest entries first, filtered; one more than [limit] is read to tell whether there are more. */
export async function activityList(db: Db, userId: string, f: ActivityFilter = {}): Promise<{ entries: ActivityItem[]; hasMore: boolean; nextBefore: number | null }> {
  const a = s.activityEntries;
  const limit = Math.min(Math.max(f.limit ?? 50, 1), 1000);
  const rows = await db.select({
    ...getTableColumns(a),
    // Whether the entry that undid this one was itself undone (a redo): then this one counts again.
    undoerUndone: sql<number | null>`(select u.undone_by from activity_entries u where u.id = "activity_entries"."undone_by")`.mapWith((v) => (v === null ? null : Number(v))),
  }).from(a)
    .where(and(
      eq(a.userId, userId),
      f.device === "web" ? isNull(a.deviceId) : f.device ? eq(a.deviceId, f.device) : undefined,
      f.kind ? eq(a.kind, f.kind) : undefined,
      f.hideSms ? eq(a.fromSms, false) : undefined,
      f.tbl ? eq(a.tbl, f.tbl) : undefined,
      f.syncId ? eq(a.syncId, f.syncId) : undefined,
      f.before ? lt(a.id, f.before) : undefined,
    )).orderBy(desc(a.id)).limit(limit + 1);
  const page = rows.slice(0, limit);
  const [lastImport] = await db.select({ id: a.id }).from(a).where(and(eq(a.userId, userId), eq(a.action, "imported"))).orderBy(desc(a.id)).limit(1);

  // Where each transaction is now, for its link.
  const txIds = [...new Set(page.filter((r) => r.tbl === "transactions" && r.syncId).map((r) => r.syncId!))];
  const now = new Map<string, { pageId: number; trashed: boolean }>();
  if (txIds.length) {
    const r = s.syncRows;
    for (const x of await db.select({ syncId: r.syncId, data: r.data, deleted: r.deleted }).from(r)
      .where(and(eq(r.userId, userId), eq(r.tbl, "transactions"), inArray(r.syncId, txIds)))) {
      if (!x.data) continue;
      const id = typeof x.data.id === "number" && x.data.id !== 0 ? x.data.id : webIdOf(x.syncId);
      now.set(x.syncId, { pageId: id, trashed: x.deleted || x.data.isDeleted === true });
    }
  }

  const entries = page.map((e) => {
    const undone = e.undoneBy !== null && e.undoerUndone === null;
    const can = undoable(e);
    const replaced = lastImport && lastImport.id > e.id && e.kind !== "bulk";
    const state: UndoState = replaced || !can.ok ? "none" : undone ? "undone" : "available";
    const reason = replaced ? "Your data was replaced by an import since." : can.ok ? undefined : can.reason;
    return {
      id: e.id, at: e.at.toISOString(), deviceId: e.deviceId, deviceName: e.deviceName, kind: e.kind as Kind, action: e.action as Action, tbl: e.tbl,
      syncId: e.syncId, label: e.label, fromSms: e.fromSms, info: e.info, undoOf: e.undoOf, undoneBy: undone ? e.undoneBy : null, undo: state, undone,
      ...(reason ? { reason } : {}), row: e.syncId ? now.get(e.syncId) ?? null : null,
    } satisfies ActivityItem;
  });
  return { entries, hasMore: rows.length > limit, nextBefore: rows.length > limit ? page[page.length - 1]!.id : null };
}

/** One entry, with its state, or null. */
export async function activityEntry(db: Db, userId: string, id: number): Promise<ActivityItem | null> {
  const r = await activityList(db, userId, { before: id + 1, limit: 1 });
  return r.entries[0]?.id === id ? r.entries[0] : null;
}

/** The devices the log names (for the filter), newest name first; old phones keep their name. */
export async function activityDevices(db: Db, userId: string): Promise<{ id: string; name: string }[]> {
  const a = s.activityEntries;
  const rows = await db.selectDistinctOn([a.deviceId], { id: a.deviceId, name: a.deviceName }).from(a)
    .where(and(eq(a.userId, userId), sql`${a.deviceId} is not null`)).orderBy(a.deviceId, desc(a.id));
  return rows.map((r) => ({ id: r.id!, name: r.name ?? "Phone" })).sort((x, y) => x.name.localeCompare(y.name));
}
