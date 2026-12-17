import "server-only";
import { and, asc, count, eq, gt, inArray, lt, max, sql } from "drizzle-orm";
import type { Db } from "../db";
import * as s from "../db/schema";
import { keptPreferences } from "../import/parse";
import type { Tx } from "../import/store";
import { type ActivityTag, type Logged, recordActivity } from "./activity";
import { type Device, lockUserSync, stillActive } from "./devices";
import { type Applied, type PushMeta, isStored, parseRow, project, withWebId } from "./projection";
import { MAX_ROW_BYTES, type SyncTable, cleanRow, isSyncTable, rowBytes, syncIdOf } from "./tables";

/** Limits (docs/sync-protocol.md, "Limits"). */
export const MAX_CHANGES = 1000;
export const MAX_PUSH_BYTES = 8 * 1024 * 1024;
export const DEFAULT_PULL = 500;
export const MAX_PULL = 1000;
/** A pull stops adding rows once this much row data is in the answer (always at least one row). */
export const MAX_PULL_BYTES = 8 * 1024 * 1024;
const CONFLICT_DAYS = 30;
const BATCH_DAYS = 7;
const DAY = 24 * 60 * 60 * 1000;
const MAX_CHANGED_AT = 8.64e15; // the largest Date

type Row = Record<string, unknown>;
export type Status = "applied" | "stale" | "rejected";
export type Reason = "unknown_table" | "bad_sync_id" | "bad_op" | "bad_changed_at" | "missing_data" | "too_large" | "invalid_row";
export interface Result { syncId: unknown; status: Status; reason?: Reason }
export interface PushAnswer { rev: number; results: Result[] }

/** A change as stored, or the reason it can't be. */
export interface Valid { tbl: SyncTable; syncId: string; deleted: boolean; changedAt: number; data: Row | null }

/**
 * Checks one change. [web]: a change the site makes itself, whose rows of the tables the site
 * adds to may lack the phone's `id` (protocol, Ids), and whose delete of a transaction may carry
 * the trashed row its tombstone keeps.
 */
export function validate(c: unknown, now: number, web = false): Valid | Reason {
  const o = (typeof c === "object" && c !== null ? c : {}) as Row;
  if (!isSyncTable(o.tbl)) return "unknown_table";
  const syncId = syncIdOf(o.syncId);
  if (!syncId) return "bad_sync_id";
  if (o.op !== "upsert" && o.op !== "delete") return "bad_op";
  if (typeof o.changedAt !== "number" || !Number.isSafeInteger(o.changedAt) || o.changedAt < 0 || o.changedAt > MAX_CHANGED_AT) return "bad_changed_at";
  // A clock ahead of ours would win every later change: it counts as now.
  const changedAt = Math.min(o.changedAt, now);
  const kept = web && o.op === "delete" && o.tbl === "transactions" && o.data != null;
  if (o.op === "delete" && !kept) return { tbl: o.tbl, syncId, deleted: true, changedAt, data: null };
  if (o.data === undefined || o.data === null) return "missing_data";
  let data = cleanRow(o.data);
  if (!data) return "invalid_row";
  if (rowBytes(data) > MAX_ROW_BYTES) return "too_large";
  if (o.tbl === "preferences") data = keptPreferences(data);
  else if (isStored(o.tbl) && !parseRow(o.tbl, web ? withWebId(o.tbl, syncId, data) : data)) return "invalid_row";
  return { tbl: o.tbl, syncId, deleted: o.op === "delete", changedAt, data };
}

/** Whether [a] wins over [b]: the later change, and on a tie the larger device id (the web's null is smallest). */
export const wins = (a: { changedAt: number; deviceId: string | null }, b: { changedAt: number; deviceId: string | null }) =>
  a.changedAt !== b.changedAt ? a.changedAt > b.changedAt : (a.deviceId ?? "") >= (b.deviceId ?? "");

/** JSON with keys in order, to tell whether two rows hold the same thing. */
function canonical(v: unknown): string {
  if (Array.isArray(v)) return `[${v.map(canonical).join(",")}]`;
  if (v && typeof v === "object") return `{${Object.keys(v).sort().map((k) => `${JSON.stringify(k)}:${canonical((v as Row)[k])}`).join(",")}}`;
  return JSON.stringify(v);
}
const sameContent = (a: { deleted: boolean; data: Row | null }, b: { deleted: boolean; data: Row | null }) =>
  a.deleted === b.deleted && (a.deleted || canonical(a.data) === canonical(b.data));

type Held = { deleted: boolean; data: Row | null; changedAt: number; deviceId: string | null; rev: number };

const userRev = async (tx: Tx | Db, userId: string) =>
  ((await tx.select({ rev: max(s.syncRows.rev) }).from(s.syncRows).where(eq(s.syncRows.userId, userId)))[0]?.rev ?? 0) as number;

/** Who is writing: a device, or the site itself (`deviceId` null) for an edit made on the web. */
export interface Writer {
  deviceId: string | null;
  /** The highest rev this writer has seen: a newer version from someone else that it overwrites is logged. */
  lastPullRev: number;
  /**
   * An edit made on the site. It was made from the version just read under the lock, so it
   * always wins (its `changedAt` moves past the held one if need be) and overwrites nothing unseen.
   */
  web?: boolean;
  /** The device's name, for the activity log. */
  name?: string;
  /** A device that has never pulled: its first sync, which the activity log sums up in one line. */
  firstSync?: boolean;
  /** What the activity log should know of this write: an undo, and who asked for it. */
  activity?: ActivityTag;
}

/**
 * What a deleted transaction's tombstone keeps: its last version, marked the way the phone's
 * trash marks it (`isDeleted`, and the hash prefixed as `softDeleteTransaction` does), so the site
 * can list it in Trash and put it back. Other tables' tombstones keep nothing.
 */
export function trashedRow(tbl: SyncTable, last: Row | null): Row | null {
  if (tbl !== "transactions" || !last) return null;
  if (last.isDeleted === true) return last;
  const hash = typeof last.transactionHash === "string" ? last.transactionHash : "";
  return { ...last, isDeleted: true, transactionHash: typeof last.id === "number" ? `DELETED_${last.id}_${hash}` : hash };
}

/**
 * Applies checked changes for one user, inside the caller's transaction and under the user's
 * sync lock: each one, last write wins (by `changedAt`, ties by device id); the version that
 * loses goes to `sync_conflicts`. Then the pages' tables are brought up to date. A device's push
 * and the site's own edits both write through here. [ids] are the sync ids as sent, for the results.
 */
export async function applyChanges(
  tx: Tx, userId: string, writer: Writer, checked: (Valid | Reason)[], ids: unknown[], meta: PushMeta, now: Date,
): Promise<Result[]> {
  const valid = checked.filter((c): c is Valid => typeof c !== "string");
  const held = new Map<string, Held>();
  const keyOf = (tbl: string, syncId: string) => `${tbl}\u0000${syncId}`;
  for (const tbl of new Set(valid.map((v) => v.tbl))) {
    const wanted = [...new Set(valid.filter((v) => v.tbl === tbl).map((v) => v.syncId))];
    for (let i = 0; i < wanted.length; i += 1000) {
      const rows = await tx.select().from(s.syncRows)
        .where(and(eq(s.syncRows.userId, userId), eq(s.syncRows.tbl, tbl), inArray(s.syncRows.syncId, wanted.slice(i, i + 1000))));
      for (const r of rows) held.set(keyOf(r.tbl, r.syncId), r);
    }
  }

  // Work out each row's final state in memory, in the batch's order, then write once per row.
  const results: Result[] = [];
  const writes = new Map<string, Valid & { bumpRev: boolean }>();
  const lost: (typeof s.syncConflicts.$inferInsert)[] = [];
  const firstBefore = new Map<string, Row | null>();
  const firstHeld = new Map<string, { deleted: boolean; data: Row | null } | null>();
  checked.forEach((checkedChange, i) => {
    if (typeof checkedChange === "string") return results.push({ syncId: ids[i], status: "rejected", reason: checkedChange });
    const key = keyOf(checkedChange.tbl, checkedChange.syncId);
    const was = held.get(key);
    let c = checkedChange;
    if (writer.web && was && c.changedAt <= was.changedAt) c = { ...c, changedAt: was.changedAt + 1 };
    if (c.deleted && !c.data) c = { ...c, data: trashedRow(c.tbl, was?.data ?? null) };
    const incoming = { ...c, deviceId: writer.deviceId };
    const same = !!was && sameContent(was, c);
    if (was && !wins(incoming, was)) {
      // The same content under an earlier time loses nothing.
      if (!same) lost.push({ userId, tbl: c.tbl, syncId: c.syncId, data: c.data, deleted: c.deleted, changedAt: c.changedAt, deviceId: writer.deviceId, lostAt: now });
      return results.push({ syncId: c.syncId, status: "stale" });
    }
    // The other version is lost if someone else wrote it and this writer hadn't seen it yet.
    if (!writer.web && was && !same && was.deviceId !== writer.deviceId && was.rev > writer.lastPullRev && !(was.changedAt === 0 && was.deviceId === null)) {
      lost.push({ userId, tbl: c.tbl, syncId: c.syncId, data: was.data, deleted: was.deleted, changedAt: was.changedAt, deviceId: was.deviceId, lostAt: now });
    }
    if (!firstBefore.has(key)) firstBefore.set(key, was && !was.deleted ? was.data : null);
    if (!firstHeld.has(key)) firstHeld.set(key, was ? { deleted: was.deleted, data: was.data } : null);
    const prev = writes.get(key);
    writes.set(key, { ...c, bumpRev: (prev?.bumpRev ?? false) || !same });
    held.set(key, { deleted: c.deleted, data: c.data, changedAt: c.changedAt, deviceId: writer.deviceId, rev: same && was ? was.rev : Number.MAX_SAFE_INTEGER });
    return results.push({ syncId: c.syncId, status: "applied" });
  });

  const rows = [...writes.values()];
  const bumped = rows.filter((w) => w.bumpRev);
  // Same content as stored: only who and when change, so other devices have nothing new to pull.
  for (const w of rows.filter((r) => !r.bumpRev)) {
    await tx.update(s.syncRows).set({ changedAt: w.changedAt, deviceId: writer.deviceId })
      .where(and(eq(s.syncRows.userId, userId), eq(s.syncRows.tbl, w.tbl), eq(s.syncRows.syncId, w.syncId)));
  }
  for (let i = 0; i < bumped.length; i += 500) {
    await tx.insert(s.syncRows).values(bumped.slice(i, i + 500).map((w) => ({
      userId, tbl: w.tbl, syncId: w.syncId, data: w.data, deleted: w.deleted, changedAt: w.changedAt, deviceId: writer.deviceId,
      rev: sql`nextval('sync_rev')`,
    }))).onConflictDoUpdate({
      target: [s.syncRows.userId, s.syncRows.tbl, s.syncRows.syncId],
      set: { data: sql`excluded.data`, deleted: sql`excluded.deleted`, changedAt: sql`excluded.changed_at`, deviceId: sql`excluded.device_id`, rev: sql`excluded.rev` },
    });
  }
  if (lost.length) for (let i = 0; i < lost.length; i += 500) await tx.insert(s.syncConflicts).values(lost.slice(i, i + 500));

  const applied: Applied[] = bumped.map((w) => ({
    tbl: w.tbl, syncId: w.syncId, before: firstBefore.get(keyOf(w.tbl, w.syncId)) ?? null, after: w.deleted ? null : w.data,
  }));
  const [info] = await tx.select({ userId: s.importInfo.userId }).from(s.importInfo).where(eq(s.importInfo.userId, userId)).limit(1);
  if (applied.length || !info) await project(tx, userId, applied, meta, now);
  const logged: Logged[] = bumped.map((w) => ({
    tbl: w.tbl, syncId: w.syncId, before: firstHeld.get(keyOf(w.tbl, w.syncId)) ?? null, after: { deleted: w.deleted, data: w.data },
  }));
  await recordActivity(tx, userId, writer, logged, now);
  // Housekeeping for this user.
  await tx.delete(s.syncConflicts).where(and(eq(s.syncConflicts.userId, userId), lt(s.syncConflicts.lostAt, new Date(now.getTime() - CONFLICT_DAYS * DAY))));
  return results;
}

/**
 * Applies a device's batch of changes through [applyChanges]. A batch already seen gets its
 * first answer again and writes nothing. [seenRev]: the cursor the phone sent with the batch,
 * unchecked; one that can't be right is ignored.
 */
export async function push(db: Db, device: Device, batchId: string, changes: unknown[], meta: PushMeta, now = new Date(), seenRev?: unknown): Promise<PushAnswer> {
  const userId = device.userId;
  return db.transaction(async (tx) => {
    await lockUserSync(tx, userId);
    // The token was checked before the lock: a takeover in between signed this phone out.
    if (!(await stillActive(tx, device.id))) throw new DeviceGone();
    const [answered] = await tx.select({ response: s.syncBatches.response }).from(s.syncBatches)
      .where(and(eq(s.syncBatches.deviceId, device.id), eq(s.syncBatches.batchId, batchId))).limit(1);
    if (answered) return answered.response as PushAnswer;

    const checked = changes.map((c) => validate(c, now.getTime()));
    const ids = changes.map((c) => (c as Row | null)?.syncId);
    const seen = typeof seenRev === "number" && Number.isSafeInteger(seenRev) && seenRev >= 0 && seenRev <= await userRev(tx, userId) ? seenRev : 0;
    const lastPullRev = Math.max(device.lastPullRev, seen);
    const writer = { deviceId: device.id, lastPullRev, name: device.name, firstSync: device.lastPullRev === 0 && seen === 0 };
    const results = await applyChanges(tx, userId, writer, checked, ids, meta, now);

    const rev = await userRev(tx, userId);
    const answer: PushAnswer = { rev, results };
    await tx.insert(s.syncBatches).values({ deviceId: device.id, batchId, response: answer, createdAt: now });
    await tx.update(s.syncDevices).set({ lastPushRev: rev }).where(eq(s.syncDevices.id, device.id));
    await tx.delete(s.syncBatches).where(and(eq(s.syncBatches.deviceId, device.id), lt(s.syncBatches.createdAt, new Date(now.getTime() - BATCH_DAYS * DAY))));
    return answer;
  });
}

export interface PulledChange { tbl: string; syncId: string; op: "upsert" | "delete"; changedAt: number; data?: Row; rev: number; deviceId: string | null }
export interface PullAnswer { changes: PulledChange[]; nextSince: number; hasMore: boolean }

export class CursorAhead extends Error {}
/** The device was signed out (another phone took over) while its push waited for the user's lock. */
export class DeviceGone extends Error {}

/**
 * Changes after rev [since], oldest first. Without [includeOwn], the device's own changes are
 * left out (it has them); `nextSince` still moves past them.
 */
export async function pull(db: Db, device: Device, since: number, limit: number, includeOwn = false): Promise<PullAnswer> {
  const userId = device.userId;
  // One snapshot for the rows and the user's latest rev: a push that commits meanwhile is wholly in the next pull.
  const answer = await db.transaction(async (tx) => {
    const top = await userRev(tx, userId);
    if (since > top) throw new CursorAhead();
    const mine = includeOwn ? undefined : sql`${s.syncRows.deviceId} is distinct from ${device.id}`;
    const rows = await tx.select({
      tbl: s.syncRows.tbl, syncId: s.syncRows.syncId, data: s.syncRows.data, deleted: s.syncRows.deleted,
      changedAt: s.syncRows.changedAt, deviceId: s.syncRows.deviceId, rev: s.syncRows.rev,
      bytes: sql<number>`coalesce(octet_length(${s.syncRows.data}::text), 0)`.mapWith(Number),
    }).from(s.syncRows).where(and(eq(s.syncRows.userId, userId), gt(s.syncRows.rev, since), mine))
      .orderBy(asc(s.syncRows.rev)).limit(limit + 1);
    const out: PulledChange[] = [];
    let bytes = 0;
    for (const r of rows.slice(0, limit)) {
      if (out.length > 0 && bytes + r.bytes > MAX_PULL_BYTES) break;
      bytes += r.bytes;
      out.push({
        tbl: r.tbl, syncId: r.syncId, op: r.deleted ? "delete" : "upsert", changedAt: r.changedAt,
        ...(r.data ? { data: r.data } : {}), rev: r.rev, deviceId: r.deviceId,
      });
    }
    const hasMore = out.length < rows.length;
    // With nothing more to send, the cursor moves to the latest rev, past this device's own changes.
    const nextSince = hasMore ? out[out.length - 1]!.rev : Math.max(since, top);
    return { changes: out, nextSince, hasMore };
  }, { isolationLevel: "repeatable read", accessMode: "read only" });
  // What the device asked from is what it has: the base for telling a conflict, with the cursor its push sends (push, above).
  if (since > device.lastPullRev) await db.update(s.syncDevices).set({ lastPullRev: since }).where(eq(s.syncDevices.id, device.id));
  return answer;
}

/** For the phone's Sync screen: the latest rev, this device, and how many rows each table holds. */
export async function status(db: Db, device: Device) {
  const userId = device.userId;
  const rows = await db.select({ tbl: s.syncRows.tbl, deleted: s.syncRows.deleted, n: count() }).from(s.syncRows)
    .where(eq(s.syncRows.userId, userId)).groupBy(s.syncRows.tbl, s.syncRows.deleted);
  const tables: Record<string, { live: number; deleted: number }> = {};
  for (const r of rows) {
    const t = (tables[r.tbl] ??= { live: 0, deleted: 0 });
    if (r.deleted) t.deleted = r.n; else t.live = r.n;
  }
  const [{ n: conflicts }] = (await db.select({ n: count() }).from(s.syncConflicts).where(eq(s.syncConflicts.userId, userId))) as [{ n: number }];
  const [account] = await db.select({ email: s.user.email, name: s.user.name }).from(s.user).where(eq(s.user.id, userId)).limit(1);
  return {
    rev: await userRev(db, userId),
    device: {
      id: device.id, name: device.name, pairedAt: device.createdAt.toISOString(), lastSeenAt: device.lastSeenAt?.toISOString() ?? null,
      lastPushRev: device.lastPushRev, lastPullRev: device.lastPullRev, signInMethod: device.signInMethod,
    },
    account: { email: account?.email ?? null, name: account?.name ?? null },
    tables, conflicts,
  };
}
