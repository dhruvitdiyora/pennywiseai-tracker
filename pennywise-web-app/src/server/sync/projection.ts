import "server-only";
import { and, asc, count, eq } from "drizzle-orm";
import type { PgColumn, PgTable } from "drizzle-orm/pg-core";
import * as s from "../db/schema";
import { ROW_TYPES, type StoredTable, localDateTimeType, readPreferences } from "../import/parse";
import { CHUNK, type Tx } from "../import/store";
import type { SyncTable } from "./tables";

/**
 * Keeps the pages' tables (the snapshot an import writes) in step with `sync_rows` after a
 * push. Rows are parsed with the import's own row types, so the pages show a synced row
 * exactly as they would show it imported.
 */

type Row = Record<string, unknown>;

/** The pages' table for each stored phone table, with its owner column. */
const TYPED: Record<StoredTable, [PgTable, PgColumn]> = {
  transactions: [s.transactions, s.transactions.userId], transaction_splits: [s.transactionSplits, s.transactionSplits.userId],
  transaction_groups: [s.transactionGroups, s.transactionGroups.userId], categories: [s.categories, s.categories.userId],
  tags: [s.tags, s.tags.userId], transaction_tag_cross_refs: [s.transactionTags, s.transactionTags.userId],
  account_balances: [s.accountBalances, s.accountBalances.userId], cards: [s.cards, s.cards.userId],
  profiles: [s.profiles, s.profiles.userId], merchant_aliases: [s.merchantAliases, s.merchantAliases.userId],
  exchange_rates: [s.exchangeRates, s.exchangeRates.userId], loans: [s.loans, s.loans.userId], loan_shares: [s.loanShares, s.loanShares.userId],
};

/**
 * Rows that only count when the rows they point at exist (the import drops them otherwise):
 * these are rebuilt whole after a push that touches them or what they point at. They are small.
 */
const DEPENDENT = ["transaction_splits", "transaction_tag_cross_refs", "loan_shares"] as const satisfies StoredTable[];
type Dependent = (typeof DEPENDENT)[number];
const PARENTS = new Set<SyncTable>(["transactions", "tags", "loans", ...DEPENDENT]);

export const isStored = (t: SyncTable): t is StoredTable => t in ROW_TYPES;
const isDependent = (t: StoredTable): t is Dependent => (DEPENDENT as readonly string[]).includes(t);

/**
 * The tables the site adds rows to itself: such a row has no phone `id` until a phone gives it one.
 * Balance rows are the ones a transaction added, trashed or restored on the site writes (balances.ts).
 */
export const WEB_MADE = new Set<SyncTable>(["transactions", "categories", "account_balances"]);

/**
 * The pages' id for a row made on the site that no phone has numbered yet: minus the first 48
 * bits of its sync id. Phone ids are always positive, so the two never meet, and the sync id can
 * be found again from it ([webIdPrefix]). Once a phone pushes the row back with its own id, the
 * row moves to that id (the old key is removed), so it is never shown twice.
 */
export function webIdOf(syncId: string): number {
  return -(Number.parseInt(syncId.slice(0, 8) + syncId.slice(9, 13), 16) || 1);
}

/** The start of the sync id a [webIdOf] id came from ("xxxxxxxx-xxxx"), or null when [id] isn't one. */
export function webIdPrefix(id: number): string | null {
  if (!Number.isSafeInteger(id) || id >= 0 || -id >= 2 ** 48) return null;
  const hex = (-id).toString(16).padStart(12, "0");
  return `${hex.slice(0, 8)}-${hex.slice(8)}`;
}

/** A row made on the site with no phone id yet. */
export const lacksId = (data: Row) => data.id === undefined || data.id === null || data.id === 0;

/** [data] with the pages' id ([webIdOf]) when it is a site-made row with no phone id yet. */
export function withWebId(tbl: SyncTable, syncId: string, data: Row | null): Row | null {
  if (!data || !WEB_MADE.has(tbl) || !lacksId(data)) return data;
  return { ...data, id: webIdOf(syncId) };
}

/** The row as the import stores it, or null when it doesn't pass the import's row type. */
export function parseRow(tbl: StoredTable, data: Row | null): Row | null {
  if (!data) return null;
  const r = ROW_TYPES[tbl].safeParse(data);
  return r.success ? (r.data as Row) : null;
}

/** The import's row → the pages' columns (its `id` becomes `sourceId`). */
function columns(parsed: Row): Row {
  const { id, ...rest } = parsed;
  return id === undefined ? rest : { sourceId: id, ...rest };
}

/** One applied change, with the row's data before and after (null = absent or deleted). */
export interface Applied { tbl: SyncTable; syncId: string; before: Row | null; after: Row | null }

export interface PushMeta { clientTime?: unknown; appVersion?: unknown; databaseVersion?: unknown }

async function upsert(tx: Tx, userId: string, tbl: Exclude<StoredTable, Dependent>, parsed: Row) {
  const [table, owner] = TYPED[tbl];
  const values: Row = { ...columns(parsed), userId };
  const t = table as unknown as Record<string, PgColumn>;
  const target = tbl === "merchant_aliases" ? [owner, t.merchantName!] : [owner, t.sourceId!];
  const set = Object.fromEntries(Object.entries(values).filter(([k]) => k !== "userId" && k !== "sourceId" && k !== "merchantName"));
  await tx.insert(table).values(values as never).onConflictDoUpdate({ target, set: set as never });
}

async function remove(tx: Tx, userId: string, tbl: Exclude<StoredTable, Dependent>, parsed: Row) {
  const [table, owner] = TYPED[tbl];
  const t = table as unknown as Record<string, PgColumn>;
  const key = tbl === "merchant_aliases" ? eq(t.merchantName!, parsed.merchantName) : eq(t.sourceId!, parsed.id);
  await tx.delete(table).where(and(eq(owner, userId), key));
}

const sameKey = (tbl: StoredTable, a: Row, b: Row) => (tbl === "merchant_aliases" ? a.merchantName === b.merchantName : a.id === b.id);

/** Rebuilds the three dependent tables from `sync_rows`, as an import of the same rows would. */
async function rebuildDependents(tx: Tx, userId: string) {
  const ids = async (column: PgColumn, owner: PgColumn, table: PgTable) =>
    new Set((await tx.select({ id: column }).from(table).where(eq(owner, userId))).map((r) => r.id as number));
  const transactionIds = await ids(s.transactions.sourceId, s.transactions.userId, s.transactions);
  const tagIds = await ids(s.tags.sourceId, s.tags.userId, s.tags);
  const loanIds = await ids(s.loans.sourceId, s.loans.userId, s.loans);
  const keep: Record<Dependent, (r: Row) => boolean> = {
    transaction_splits: (r) => transactionIds.has(r.transactionId as number),
    transaction_tag_cross_refs: (r) => transactionIds.has(r.transactionId as number) && tagIds.has(r.tagId as number),
    loan_shares: (r) => transactionIds.has(r.transactionId as number) && loanIds.has(r.loanId as number),
  };
  for (const tbl of DEPENDENT) {
    const [table, owner] = TYPED[tbl];
    await tx.delete(table).where(eq(owner, userId));
    const rows = await tx.select({ data: s.syncRows.data }).from(s.syncRows)
      .where(and(eq(s.syncRows.userId, userId), eq(s.syncRows.tbl, tbl), eq(s.syncRows.deleted, false))).orderBy(asc(s.syncRows.rev));
    const seen = new Set<string>();
    const out: Row[] = [];
    for (const { data } of rows) {
      const parsed = parseRow(tbl, data);
      if (!parsed) continue;
      const key = tbl === "transaction_tag_cross_refs" ? `${parsed.transactionId}:${parsed.tagId}` : String(parsed.id);
      if (seen.has(key) || !keep[tbl](parsed)) continue;
      seen.add(key);
      out.push({ ...columns(parsed), userId });
    }
    for (let i = 0; i < out.length; i += CHUNK) await tx.insert(table).values(out.slice(i, i + CHUNK) as never);
  }
}

/**
 * Brings the pages' tables up to date with these applied changes, and stamps `import_info`, so
 * the in-memory copy the pages read (keyed by its time) is read again.
 */
export async function project(tx: Tx, userId: string, applied: Applied[], meta: PushMeta, now: Date) {
  let dependents = false;
  let prefs: { data: Row | null } | null = null;
  for (const { tbl, syncId, before, after } of applied) {
    if (tbl === "preferences") { prefs = { data: after }; continue; }
    if (!isStored(tbl)) continue;
    if (PARENTS.has(tbl)) dependents = true;
    if (isDependent(tbl)) continue;
    const old = parseRow(tbl, withWebId(tbl, syncId, before));
    const next = parseRow(tbl, withWebId(tbl, syncId, after));
    if (old && !(next && sameKey(tbl, old, next))) await remove(tx, userId, tbl, old);
    if (next) await upsert(tx, userId, tbl, next);
  }
  if (dependents) await rebuildDependents(tx, userId);
  await stampInfo(tx, userId, meta, prefs, now);
}

/** `import_info` for synced data: the counts the Import page shows, the settings, and when it changed. */
async function stampInfo(tx: Tx, userId: string, meta: PushMeta, prefs: { data: Row | null } | null, now: Date) {
  const [held] = await tx.select().from(s.importInfo).where(eq(s.importInfo.userId, userId)).limit(1);
  const counts: Record<string, { stored: number; skipped: number }> = {};
  for (const tbl of Object.keys(TYPED) as StoredTable[]) {
    const [table, owner] = TYPED[tbl];
    const [{ n }] = (await tx.select({ n: count() }).from(table).where(eq(owner, userId))) as [{ n: number }];
    counts[tbl] = { stored: n, skipped: 0 };
  }
  const created = localDateTimeType.safeParse(meta.clientTime);
  const version = typeof meta.appVersion === "string" ? meta.appVersion.replaceAll("\0", "").toWellFormed().slice(0, 60) : null;
  const dbVersion = Number.isInteger(meta.databaseVersion) && Math.abs(meta.databaseVersion as number) < 2 ** 31 ? (meta.databaseVersion as number) : null;
  const values = {
    userId,
    // Strictly later than before: the pages' in-memory copy is keyed by it.
    importedAt: held && held.importedAt.getTime() >= now.getTime() ? new Date(held.importedAt.getTime() + 1) : now,
    backupCreated: created.success ? created.data : (held?.backupCreated ?? null),
    format: "PennyWise Sync",
    appVersion: version ?? held?.appVersion ?? "",
    databaseVersion: dbVersion ?? held?.databaseVersion ?? 0,
    counts,
    settings: prefs ? readPreferences(prefs.data) : (held?.settings ?? readPreferences(undefined)),
  };
  const { importedAt, backupCreated, format, appVersion, databaseVersion, settings } = values;
  await tx.insert(s.importInfo).values(values)
    .onConflictDoUpdate({ target: s.importInfo.userId, set: { importedAt, backupCreated, format, appVersion, databaseVersion, counts, settings } });
}
