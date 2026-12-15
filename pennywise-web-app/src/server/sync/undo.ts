import "server-only";
import { and, desc, eq, gt, or, sql } from "drizzle-orm";
import type { Db } from "../db";
import * as s from "../db/schema";
import type { Tx } from "../import/store";
import { dec } from "@/core/decimal";
import { type ActivityItem, type ActivityTag, REASONS, activityEntry, loanChange, settleStillSyncing, undoable } from "./activity";
import { BalanceBook } from "./balances";
import { remainingFor } from "./loan-left";
import { splitTotal, withMoneyBack } from "./money-back";
import { trashedRow } from "./sync";
import { type SyncTable, isSyncTable } from "./tables";
import { EditError, type Held, type WebChange, categoryChanges, categoryFields, settledLoan, webWrite } from "./web";

/**
 * Undo and Redo of an activity entry (docs/activity-log-plan.md, "Undo"). An undo is a new change
 * made now on the site, through [webWrite] and the same steps as the site's own edits (Move to trash,
 * Restore, Edit), so balances, splits, money back and the phone follow as they do for those. It puts
 * back only the fields the entry changed, and refuses, saying why, when that wouldn't be safe.
 * Redo is the undo of the undo.
 */

type Row = Record<string, unknown>;
type Fields = Record<string, [unknown, unknown]>;

const refuse = (message: string) => new EditError(message, 409);
const GONE = () => new EditError("That entry isn't in your activity any more. Reload the page.", 404);
const same = (a: unknown, b: unknown) => JSON.stringify(a ?? null) === JSON.stringify(b ?? null);
const isTrashed = (r: { deleted: boolean; data: Row | null }) => r.deleted || r.data?.isDeleted === true;

const FIELD_NAMES: Record<string, string> = {
  category: "category", description: "note", excludedFromAnalytics: "“exclude from analytics”", merchantName: "merchant", name: "name",
  color: "colour", isIncome: "kind", systemName: "name", status: "status", remainingAmount: "amount left", settledAt: "settled date",
};
const fieldName = (k: string) => FIELD_NAMES[k] ?? k;
const shown = (k: string, v: unknown) => (v === null || v === undefined || v === "" ? "empty" : typeof v === "boolean" ? (v ? "on" : "off")
  : k === "remainingAmount" ? "a different amount" : `“${String(v).slice(0, 60)}”`);

/** The row as stored now, live or trashed, or null. */
async function current(tx: Tx, userId: string, tbl: SyncTable, syncId: string): Promise<{ syncId: string; data: Row | null; deleted: boolean } | null> {
  const r = s.syncRows;
  const [row] = await tx.select({ syncId: r.syncId, data: r.data, deleted: r.deleted }).from(r)
    .where(and(eq(r.userId, userId), eq(r.tbl, tbl), eq(r.syncId, syncId))).limit(1);
  return row ?? null;
}

/** Every field the entry changed still holds what the entry left there; else why not. */
function unchangedSince(now: Row, fields: Fields) {
  for (const [k, [, after]] of Object.entries(fields)) {
    if (!same(now[k], after)) throw refuse(`The ${fieldName(k)} was changed again since: it is ${shown(k, now[k])} now. Undo that change first, or change it by hand.`);
  }
}

/** Why trashing this transaction now could leave a split, a loan or money back wrong; null when it can't. */
async function tiedUp(tx: Tx, userId: string, d: Row): Promise<string | null> {
  if (d.loanId != null) return "It is part of a loan now. Remove it from the loan on your phone first.";
  if (d.lentSharesTotal != null) return "It is split with people now. Remove the split first.";
  if (d.transferPairId != null) return "It is one side of a transfer now. Undo the transfer on your phone first.";
  if (d.refundedTotal != null || d.refundLinkedTotal != null) return "It has money back linked to it now. Unlink it first.";
  const id = typeof d.id === "number" ? String(d.id) : null;
  if (id === null) return null; // made on the site and not on a phone yet: nothing can point at it
  const r = s.syncRows;
  const linked = await tx.select({ tbl: r.tbl }).from(r).where(and(eq(r.userId, userId), eq(r.deleted, false), or(
    and(eq(r.tbl, "loan_shares"), sql`${r.data}->>'transactionId' = ${id}`),
    and(eq(r.tbl, "refund_links"), or(sql`${r.data}->>'purchaseId' = ${id}`, sql`${r.data}->>'refundId' = ${id}`)),
    and(eq(r.tbl, "goal_contributions"), sql`${r.data}->>'transactionId' = ${id}`),
    and(eq(r.tbl, "borrowed_bills"), sql`${r.data}->>'transactionId' = ${id}`),
  ))).limit(1);
  if (!linked.length) return null;
  return { loan_shares: "It is split with people now. Remove the split first.", refund_links: "It has money back linked to it now. Unlink it first.",
    goal_contributions: "It counts toward a goal now. Remove it from the goal first.", borrowed_bills: "It is a bill someone else paid now. Change that on your phone first." }[linked[0]!.tbl] ?? null;
}

/** The changes that undo [e], against the rows as they are now. */
async function undoChanges(tx: Tx, userId: string, e: ActivityItem, local: string): Promise<{ changes: WebChange[]; after?: (tx: Tx) => Promise<void> }> {
  if (!e.syncId || !isSyncTable(e.tbl)) throw refuse("This can't be undone.");
  const row = await current(tx, userId, e.tbl, e.syncId);
  if (!row || !row.data) throw refuse("It isn't there any more, so there is nothing to change back.");
  const fields = (e.info.fields ?? {}) as Fields;

  if (e.tbl === "transactions") {
    if (e.action === "added" || e.action === "restored") {
      // Undo = Move to trash, as the site's own (trashTransaction).
      if (isTrashed(row)) throw refuse("It is in the trash already.");
      const why = await tiedUp(tx, userId, row.data);
      if (why) throw refuse(why);
      const data = { ...trashedRow("transactions", row.data)!, updatedAt: local };
      const book = await BalanceBook.load(tx, userId, local);
      await book.trashed(row.syncId, row.data, data);
      return { changes: [...await withMoneyBack(tx, userId, [{ tbl: "transactions", syncId: row.syncId, op: "delete", data }], local), ...book.changes()] };
    }
    if (e.action === "trashed") {
      // Undo = Restore, as the site's own (restoreTransaction).
      if (!isTrashed(row)) throw refuse("It isn't in the trash any more.");
      const data = { ...row.data, ...(await splitTotal(tx, userId, row.data)), isDeleted: false, updatedAt: local };
      const book = await BalanceBook.load(tx, userId, local);
      await book.restored(row.syncId, row.data, data);
      return { changes: [...await withMoneyBack(tx, userId, [{ tbl: "transactions", syncId: row.syncId, op: "upsert", data }], local), ...book.changes()] };
    }
    // A field change: those fields back, as the site's Edit writes them.
    if (isTrashed(row)) throw refuse("It is in the trash now. Restore it first.");
    unchangedSince(row.data, fields);
    const next: Row = { ...row.data };
    for (const [k, [before]] of Object.entries(fields)) next[k] = before ?? null;
    if ("category" in fields) {
      const name = String(fields.category![0] ?? "");
      const r = s.syncRows;
      const there = await tx.select({ n: sql<number>`1` }).from(r)
        .where(and(eq(r.userId, userId), eq(r.tbl, "categories"), eq(r.deleted, false), sql`${r.data}->>'name' = ${name}`)).limit(1);
      if (!there.length) throw refuse(`The category “${name}” isn't there any more.`);
    }
    next.updatedAt = local;
    return { changes: [{ tbl: "transactions", syncId: row.syncId, op: "upsert", data: next }] };
  }

  if (row.deleted) throw refuse("It was deleted since.");
  if (e.tbl === "categories") {
    unchangedSince(row.data, fields);
    const before = (k: string) => (k in fields ? fields[k]![0] : row.data![k]);
    const f = categoryFields({ name: before("name"), color: before("color"), isIncome: before("isIncome") });
    const made = await categoryChanges(tx, userId, { syncId: row.syncId, data: row.data, deleted: false } satisfies Held, f, local);
    const lead = made.changes[0];
    // The colour exactly as it was (the form writes upper case; a phone may not have).
    if (lead?.data && "color" in fields && typeof fields.color![0] === "string") lead.data.color = fields.color![0];
    return { changes: made.changes, after: made.after };
  }
  if (e.tbl === "loans") {
    const kind = loanChange(fields);
    if (kind === "settle") {
      // As the phone's LoanRepository.reopenLoan: open, not settled, and what is left worked out
      // from the rows as they are now (remainingFor), never the old figure from the log.
      if (row.data.status !== "SETTLED") throw refuse("It is open again already.");
      const left = await remainingFor(tx, userId, row.data);
      if (left === null) throw refuse(REASONS.cantWorkOut);
      if (dec(left).isZero()) throw refuse(REASONS.paidOff);
      return { changes: [{ tbl: "loans", syncId: row.syncId, op: "upsert", data: { ...row.data, status: "ACTIVE", remainingAmount: left, settledAt: null, updatedAt: local } }] };
    }
    if (kind === "reopen") {
      // Only as a Redo of a settle: settled again, as Settle up does (settledLoan).
      if (row.data.status === "SETTLED") throw refuse("It is settled already.");
      return { changes: [{ tbl: "loans", syncId: row.syncId, op: "upsert", data: settledLoan(row.data, local) }] };
    }
    throw refuse(kind === "repayment" ? REASONS.repayment : REASONS.other);
  }
  throw refuse("This kind of change can't be undone here yet.");
}

/** The entry with its state, read under the lock. */
async function load(tx: Tx, userId: string, id: number, now: Date) {
  const e = await activityEntry(tx as unknown as Db, userId, id, now);
  if (!e) throw GONE();
  return e;
}

async function importedSince(tx: Tx, userId: string, id: number) {
  const a = s.activityEntries;
  return (await tx.select({ id: a.id }).from(a).where(and(eq(a.userId, userId), eq(a.action, "imported"), gt(a.id, id))).limit(1)).length > 0;
}

/** Runs the undo of entry [targetId]; [check] says whether the entry may be undone now. */
async function run(db: Db, userId: string, targetId: number, check: (e: ActivityItem) => void, local: string, now: Date, by?: ActivityTag["by"]) {
  await webWrite(db, userId, now, async (tx) => {
    const e = await load(tx, userId, targetId, now);
    check(e);
    if (await importedSince(tx, userId, e.id)) throw refuse("Your data was replaced by an import since, so this can't be undone.");
    const { changes, after } = await undoChanges(tx, userId, e, local);
    if (!changes.length) throw refuse("Nothing would change.");
    return { changes, result: undefined, after };
  }, { undoOf: targetId, ...(by ? { by } : {}) });
  const a = s.activityEntries;
  const [made] = await db.select({ id: a.id }).from(a).where(and(eq(a.userId, userId), eq(a.undoOf, targetId))).orderBy(desc(a.id)).limit(1);
  return made ? await activityEntry(db, userId, made.id, now) : null;
}

/**
 * Undoes entry [id]: answers the entry the undo made (its `undoOf` is [id]). [by]: the phone that
 * asked, when it wasn't the site; the change itself is the site's, so that phone gets it on its next pull.
 */
export async function undoActivity(db: Db, userId: string, id: number, local: string, now = new Date(), by?: ActivityTag["by"]) {
  return run(db, userId, id, (e) => {
    if (e.undone) throw refuse("It is undone already. Use Redo to make it again.");
    const can = undoable(e);
    if (!can.ok) throw refuse(can.reason);
    if (settleStillSyncing(e, now)) throw refuse(REASONS.syncing);
  }, local, now, by);
}

/** Redoes entry [id] (one that was undone): the undo of the entry that undid it. */
export async function redoActivity(db: Db, userId: string, id: number, local: string, now = new Date(), by?: ActivityTag["by"]) {
  const e = await activityEntry(db, userId, id, now);
  if (!e) throw GONE();
  if (!e.undone || e.undoneBy === null) throw refuse("It isn't undone, so there is nothing to redo.");
  const undoer = e.undoneBy;
  return run(db, userId, undoer, (u) => {
    if (u.undone) throw refuse("It was redone already. Reload the page.");
    if (u.undoOf !== id) throw GONE();
    // The undo entry is undoable as its own kind of change, as if it were not an undo.
    const can = undoable(u, true);
    if (!can.ok) throw refuse(can.reason);
  }, local, now, by);
}
