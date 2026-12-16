import "server-only";
import { eq, sql } from "drizzle-orm";
import type { Db } from "../db";
import * as s from "../db/schema";
import { keptPreferences, parseBackupValue } from "../import/parse";
import { type Tx, clear, replaceSnapshotIn } from "../import/store";
import { clearActivity, recordImport } from "./activity";
import { hasPairedDevice, lockUserSync } from "./devices";
import { isStored, parseRow } from "./projection";
import { MAX_ROW_BYTES, SYNC_TABLES, cleanRow, localKey, rowBytes, seedSyncId } from "./tables";

/** A file import while sync is on would fight the phone's live data. */
export class SyncOnError extends Error {
  constructor() { super("Sync is on; unpair your phone to import a file."); }
}

type Row = Record<string, unknown>;
const isObj = (v: unknown): v is Row => typeof v === "object" && v !== null && !Array.isArray(v);

/**
 * The sync rows a backup file stands for: every synced table's rows, each with the stable id
 * [seedSyncId] gives it, `changedAt` 0 (so any change from a device wins) and no device. Rows of
 * the pages' tables must pass the import's row type; others need a key and to fit [MAX_ROW_BYTES].
 * A key seen twice keeps its first row, as the import does.
 */
export function seedRows(root: unknown): { tbl: string; syncId: string; data: Row }[] {
  const database = isObj(root) && isObj(root.database) ? root.database : {};
  const out: { tbl: string; syncId: string; data: Row }[] = [];
  for (const tbl of SYNC_TABLES) {
    if (tbl === "preferences") {
      out.push({ tbl, syncId: seedSyncId(tbl, "settings"), data: keptPreferences(isObj(root) ? root.preferences : undefined) });
      continue;
    }
    const source = database[tbl];
    if (!Array.isArray(source)) continue;
    const seen = new Set<string>();
    for (const raw of source) {
      const data = cleanRow(raw);
      if (!data || rowBytes(data) > MAX_ROW_BYTES) continue;
      if (isStored(tbl) && !parseRow(tbl, data)) continue;
      const key = localKey(tbl, data);
      if (key === null || seen.has(key)) continue;
      seen.add(key);
      out.push({ tbl, syncId: seedSyncId(tbl, key), data });
    }
  }
  return out;
}

async function replaceSyncRows(tx: Tx, userId: string, rows: { tbl: string; syncId: string; data: Row }[]) {
  await tx.delete(s.syncRows).where(eq(s.syncRows.userId, userId));
  for (let i = 0; i < rows.length; i += 500) {
    await tx.insert(s.syncRows).values(rows.slice(i, i + 500).map((r) => ({
      userId, tbl: r.tbl, syncId: r.syncId, data: r.data, deleted: false, changedAt: 0, deviceId: null, rev: sql`nextval('sync_rev')`,
    })));
  }
}

/**
 * Imports a backup file (already read as JSON): the pages' tables, and the user's sync rows so
 * a later first sync starts from it. Refused with [SyncOnError] while a phone is paired. All or nothing.
 */
export async function importBackup(db: Db, userId: string, root: unknown, now = new Date()) {
  return db.transaction(async (tx) => {
    await lockUserSync(tx, userId);
    if (await hasPairedDevice(tx, userId)) throw new SyncOnError();
    return importBackupIn(tx, userId, root, now);
  });
}

/** [importBackup] inside a transaction that holds the user's sync lock. */
export async function importBackupIn(tx: Tx, userId: string, root: unknown, now: Date) {
  const backup = parseBackupValue(root);
  await replaceSnapshotIn(tx, userId, backup, now);
  const rows = seedRows(root);
  await replaceSyncRows(tx, userId, rows);
  await recordImport(tx, userId, { transactions: rows.filter((r) => r.tbl === "transactions").length, rows: rows.length }, now);
  return backup;
}

/** Deletes the user's data, sync rows included. Refused with [SyncOnError] while a phone is paired. */
export async function deleteData(db: Db, userId: string) {
  await db.transaction(async (tx) => {
    await lockUserSync(tx, userId);
    if (await hasPairedDevice(tx, userId)) throw new SyncOnError();
    await clear(tx, userId);
    await tx.delete(s.syncRows).where(eq(s.syncRows.userId, userId));
    await clearActivity(tx, userId);
  });
}
