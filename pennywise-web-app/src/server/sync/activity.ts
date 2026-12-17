import "server-only";
import { and, getTableColumns, desc, eq, gt, inArray, isNull, lt, sql } from "drizzle-orm";
import type { Db } from "../db";
import * as s from "../db/schema";
import type { Tx } from "../import/store";
import { dec } from "@/core/decimal";
import { type Action, type Kind, type Logged, type NewEntry, entriesOf, entryLookups, loanChange, txAccounts } from "./activity-entries";
import { remainingFor } from "./loan-left";
import { webIdOf } from "./projection";

/**
 * The activity log (docs/activity-log-plan.md): one entry per thing a person did, written by
 * `applyChanges` in the same transaction as the change, so only writes that won and changed
 * something are logged, and a batch sent again (which writes nothing) logs nothing.
 */

type Row = Record<string, unknown>;

export { type Action, type Kind, type Logged, type NewEntry, changedFields, entriesOf, labelOf, loanChange } from "./activity-entries";

/** What a write tells the log about itself: the entry it undoes, and who asked when that isn't the writer. */
export interface ActivityTag { undoOf?: number; by?: { deviceId: string; deviceName: string } }

/** Who wrote: the writer `applyChanges` got (its activity fields only). */
interface Author { deviceId: string | null; name?: string; firstSync?: boolean; activity?: ActivityTag }

/** Kept this long, then cleared in the per-user housekeeping. */
export const KEEP_DAYS = 365;
/** A push that would list more entries than this is summed up in one line. */
export const BULK_ENTRIES = 100;
/** A device's bulk lines within this long are one line (a first sync comes in several batches). */
const BULK_MERGE_MS = 30 * 60_000;
/** A device's account entries within this long, for the same account and the same new values, are one entry. */
const ACCOUNT_MERGE_MS = 30 * 60_000;
/** A balance guessed "set by hand" this soon before a batch with a transaction on that account was that transaction's (the phone sends balances first). */
const SAME_SYNC_MS = 2 * 60_000;
/**
 * A settle a phone pushed can't be undone this soon: the repayment that paid it off may still be
 * on its way in the next batch (the phone sends loans before transactions).
 */
export const SETTLE_WAIT_MS = 2 * 60_000;
const DAY = 24 * 3600_000;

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
  const entries = entriesOf(logged, await entryLookups(tx, userId, logged));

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
  if (writer.deviceId && !writer.activity) await sameSync(tx, userId, writer.deviceId, logged, now);
  const fresh = writer.deviceId && !writer.activity ? await mergeAccounts(tx, userId, writer.deviceId, entries, now) : entries;
  if (!fresh.length) return;
  return insertEntries(tx, userId, writer, by, fresh, now);
}

/**
 * Only for a balance the rows couldn't tell ([setByHand] "unsure": a new OPENING row, which
 * `ensureManualOpening` writes during a transaction or an Update balance alike), told by the old
 * rule (`info.guessed`). The phone sends an account's balance rows before its transactions, so a
 * big sync can put a transaction's balance move in the batch before it. When this batch brings a
 * transaction on that account, or an SMS, the guessed "balance" that device logged moments ago is
 * taken off (and the entry with it when nothing else is left).
 */
async function sameSync(tx: Tx, userId: string, deviceId: string, logged: Logged[], now: Date) {
  const touched = txAccounts(logged);
  if (!touched.keys.size && !touched.last4.size && !touched.sms) return;
  const a = s.activityEntries;
  const recent = await tx.select({ id: a.id, info: a.info }).from(a).where(and(eq(a.userId, userId), eq(a.deviceId, deviceId), eq(a.tbl, "account_balances"),
    eq(a.action, "changed"), gt(a.at, new Date(now.getTime() - SAME_SYNC_MS)), isNull(a.undoneBy), sql`${a.info}->>'guessed' = 'true'`));
  for (const e of recent) {
    const fields = { ...((e.info.fields ?? {}) as Record<string, unknown>) };
    const [bank, last4] = Array.isArray(e.info.account) ? (e.info.account as string[]) : ["", ""];
    if (!("balance" in fields || "openingBalance" in fields)) continue;
    if (!touched.sms && !touched.keys.has(`${bank}\u0000${last4}`) && !touched.last4.has(last4 ?? "")) continue;
    delete fields.balance;
    delete fields.openingBalance;
    if (Object.keys(fields).length) await tx.update(a).set({ info: { ...e.info, fields } }).where(eq(a.id, e.id));
    else await tx.delete(a).where(eq(a.id, e.id));
  }
}

/**
 * An account setting the phone wrote on more rows than fit one batch arrives in several: the same
 * account, the same new values, from the same device within [ACCOUNT_MERGE_MS] is one entry.
 */
async function mergeAccounts(tx: Tx, userId: string, deviceId: string, entries: NewEntry[], now: Date): Promise<NewEntry[]> {
  const a = s.activityEntries;
  const out: NewEntry[] = [];
  for (const e of entries) {
    if (e.tbl !== "account_balances" || e.action !== "changed" || !Array.isArray(e.info.account)) { out.push(e); continue; }
    const after = (f: unknown) => JSON.stringify(Object.entries((f ?? {}) as Record<string, [unknown, unknown]>).map(([k, v]) => [k, v[1]]).sort());
    const recent = await tx.select({ id: a.id, info: a.info }).from(a).where(and(eq(a.userId, userId), eq(a.deviceId, deviceId), eq(a.tbl, "account_balances"),
      eq(a.action, "changed"), gt(a.at, new Date(now.getTime() - ACCOUNT_MERGE_MS)), sql`${a.info}->'account' = ${JSON.stringify(e.info.account)}::jsonb`)).orderBy(desc(a.id)).limit(5);
    const match = recent.find((r) => after(r.info.fields) === after(e.info.fields));
    if (!match) { out.push(e); continue; }
    const rows = (typeof match.info.rows === "number" ? match.info.rows : 0) + (typeof e.info.rows === "number" ? e.info.rows : 0);
    await tx.update(a).set({ info: { ...match.info, rows } }).where(eq(a.id, match.id));
  }
  return out;
}

async function insertEntries(tx: Tx, userId: string, writer: Author, by: { deviceId: string; deviceName: string } | null, entries: NewEntry[], now: Date) {
  const a = s.activityEntries;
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


/** One line when a phone signs in and signs the account's other phone(s) out ("Pixel 10 took over from Pixel 9"). Never undone. */
export async function recordTakeover(tx: Tx, userId: string, by: { deviceId: string; deviceName: string }, from: string[], now: Date) {
  await tx.insert(s.activityEntries).values({ userId, at: now, deviceId: by.deviceId, deviceName: by.deviceName, kind: "bulk", action: "took_over", tbl: "sync", syncId: null,
    label: "", info: { from } });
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

/** The one-line reasons a view-only entry shows (kept short: many entries can show one). */
export const REASONS = {
  bulk: "A summary: it can't be undone line by line.",
  takeover: "Moving the account to another phone can't be undone here: sign in on the other phone again.",
  undo: "Use Redo on the change it undid.",
  txFields: "Amount, type, account or date changes can't be undone here.",
  gone: "Deleted for good: nothing to put back.",
  category: "Only a name, colour or kind can be undone here.",
  paidOff: "Paid off by a repayment: remove it on your phone.",
  onLoan: "It is on a loan: remove it on your phone.",
  repayment: "Remove the repayment on your phone instead.",
  reopen: "Reopening can't be undone here: settle up again.",
  links: "Change the split, tags or links on your phone.",
  account: "Change the account back on your phone.",
  other: "Change it back on your phone.",
  imported: "Your data was replaced by an import since.",
  cantWorkOut: "Can't work out what is still owed: reopen it on your phone.",
  syncing: "Still syncing: try again in a minute.",
} as const;

/** A settle a phone pushed less than [SETTLE_WAIT_MS] ago (not an undo or redo): its repayment may not be here yet. */
export function settleStillSyncing(e: { deviceId: string | null; tbl: string; info: Row; undoOf: number | null; at: Date | string }, now: Date): boolean {
  if (e.deviceId === null || e.undoOf !== null || e.tbl !== "loans") return false;
  if (loanChange((e.info.fields ?? {}) as Record<string, [unknown, unknown]>) !== "settle") return false;
  return now.getTime() - new Date(e.at).getTime() < SETTLE_WAIT_MS;
}

/**
 * Whether an entry can be undone at all (the checks against the row as it is now come at undo
 * time), or why not. [redo]: asked of an undo's own entry when it is being undone again (Redo).
 */
export function undoable(e: { kind: string; action: string; tbl: string; info: Row; undoOf: number | null }, redo = false): { ok: true } | { ok: false; reason: string } {
  if (e.action === "took_over") return { ok: false, reason: REASONS.takeover };
  if (e.kind === "bulk") return { ok: false, reason: REASONS.bulk };
  if (e.undoOf !== null && !redo) return { ok: false, reason: REASONS.undo };
  const fieldMap = (e.info.fields ?? {}) as Record<string, [unknown, unknown]>;
  const fields = Object.keys(fieldMap);
  if (e.info.links) return { ok: false, reason: REASONS.links };
  if (e.tbl === "transactions") {
    if ((e.action === "added" || e.action === "restored") && e.info.onLoan === true) return { ok: false, reason: REASONS.onLoan };
    if (e.action === "added" || e.action === "restored" || e.action === "trashed") return { ok: true };
    if (e.action === "changed") return fields.every((f) => UNDO_TX_FIELDS.has(f)) ? { ok: true } : { ok: false, reason: REASONS.txFields };
    return { ok: false, reason: REASONS.gone };
  }
  if (e.tbl === "categories" && e.action === "changed") {
    return fields.every((f) => UNDO_CATEGORY_FIELDS.has(f)) ? { ok: true } : { ok: false, reason: REASONS.category };
  }
  if (e.tbl === "loans" && e.action === "changed") {
    // Only a settle, as the phone's reopenLoan undoes it (docs/activity-log-plan.md, "Loans").
    switch (loanChange(fieldMap)) {
      case "settle": return e.info.byRepayment === true ? { ok: false, reason: REASONS.paidOff } : { ok: true };
      case "reopen": return redo ? { ok: true } : { ok: false, reason: REASONS.reopen };
      case "repayment": return { ok: false, reason: REASONS.repayment };
      default: return { ok: false, reason: REASONS.other };
    }
  }
  if (e.tbl === "account_balances") return { ok: false, reason: REASONS.account };
  return { ok: false, reason: REASONS.other };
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

/** The newest entries first, filtered; one more than [limit] is read to tell whether there are more. [now]: the clock, for a settle still syncing. */
export async function activityList(db: Db, userId: string, f: ActivityFilter = {}, now = new Date()): Promise<{ entries: ActivityItem[]; hasMore: boolean; nextBefore: number | null }> {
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
  const rowsNow = new Map<string, { pageId: number; trashed: boolean }>();
  if (txIds.length) {
    const r = s.syncRows;
    for (const x of await db.select({ syncId: r.syncId, data: r.data, deleted: r.deleted }).from(r)
      .where(and(eq(r.userId, userId), eq(r.tbl, "transactions"), inArray(r.syncId, txIds)))) {
      if (!x.data) continue;
      const id = typeof x.data.id === "number" && x.data.id !== 0 ? x.data.id : webIdOf(x.syncId);
      rowsNow.set(x.syncId, { pageId: id, trashed: x.deleted || x.data.isDeleted === true });
    }
  }

  // A settle offered for Undo: whether repayments have paid the loan off by now (in whatever batch
  // they came), or what is owed can't be worked out. Either way reopening it here would be wrong.
  const settleWhy = new Map<number, string>();
  for (const e of page) {
    if (e.tbl !== "loans" || !e.syncId || e.undoneBy !== null || e.undoOf !== null || loanChange((e.info.fields ?? {}) as Record<string, [unknown, unknown]>) !== "settle") continue;
    const r = s.syncRows;
    const [loan] = await db.select({ data: r.data, deleted: r.deleted }).from(r).where(and(eq(r.userId, userId), eq(r.tbl, "loans"), eq(r.syncId, e.syncId))).limit(1);
    if (!loan?.data || loan.deleted || loan.data.status !== "SETTLED") continue; // undo says why
    const left = await remainingFor(db, userId, loan.data);
    if (left === null) settleWhy.set(e.id, REASONS.cantWorkOut);
    else if (dec(left).isZero()) settleWhy.set(e.id, REASONS.paidOff);
  }

  const entries = page.map((e) => {
    const undone = e.undoneBy !== null && e.undoerUndone === null;
    const can = undoable(e);
    const replaced = lastImport && lastImport.id > e.id && e.kind !== "bulk";
    const late = undone ? undefined : settleWhy.get(e.id) ?? (settleStillSyncing(e, now) ? REASONS.syncing : undefined);
    const state: UndoState = replaced || !can.ok || late ? "none" : undone ? "undone" : "available";
    const reason = replaced ? REASONS.imported : !can.ok ? can.reason : late;
    return {
      id: e.id, at: e.at.toISOString(), deviceId: e.deviceId, deviceName: e.deviceName, kind: e.kind as Kind, action: e.action as Action, tbl: e.tbl,
      syncId: e.syncId, label: e.label, fromSms: e.fromSms, info: e.info, undoOf: e.undoOf, undoneBy: undone ? e.undoneBy : null, undo: state, undone,
      ...(reason ? { reason } : {}), row: e.syncId ? rowsNow.get(e.syncId) ?? null : null,
    } satisfies ActivityItem;
  });
  return { entries, hasMore: rows.length > limit, nextBefore: rows.length > limit ? page[page.length - 1]!.id : null };
}

/** One entry, with its state, or null. */
export async function activityEntry(db: Db, userId: string, id: number, now = new Date()): Promise<ActivityItem | null> {
  const r = await activityList(db, userId, { before: id + 1, limit: 1 }, now);
  return r.entries[0]?.id === id ? r.entries[0] : null;
}

/** The devices the log names (for the filter), newest name first; old phones keep their name. */
export async function activityDevices(db: Db, userId: string): Promise<{ id: string; name: string }[]> {
  const a = s.activityEntries;
  const rows = await db.selectDistinctOn([a.deviceId], { id: a.deviceId, name: a.deviceName }).from(a)
    .where(and(eq(a.userId, userId), sql`${a.deviceId} is not null`)).orderBy(a.deviceId, desc(a.id));
  return rows.map((r) => ({ id: r.id!, name: r.name ?? "Phone" })).sort((x, y) => x.name.localeCompare(y.name));
}
