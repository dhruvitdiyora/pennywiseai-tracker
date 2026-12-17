import "server-only";
import { eq, sql } from "drizzle-orm";
import type { PgColumn, PgTable } from "drizzle-orm/pg-core";
import type { Db } from "../db";
import * as s from "../db/schema";
import type { ParsedBackup } from "./parse";

/** Every table of a user's snapshot, each with its owner column. */
export const SNAPSHOT: [PgTable, PgColumn][] = [
  [s.importInfo, s.importInfo.userId], [s.transactions, s.transactions.userId], [s.transactionSplits, s.transactionSplits.userId],
  [s.transactionGroups, s.transactionGroups.userId], [s.categories, s.categories.userId], [s.tags, s.tags.userId],
  [s.transactionTags, s.transactionTags.userId], [s.accountBalances, s.accountBalances.userId], [s.cards, s.cards.userId],
  [s.profiles, s.profiles.userId], [s.merchantAliases, s.merchantAliases.userId], [s.exchangeRates, s.exchangeRates.userId],
  [s.loans, s.loans.userId], [s.loanShares, s.loanShares.userId],
];
// Rows per insert. Postgres takes 65,535 parameters a statement, but PGlite (development, the live-site test)
// breaks past 32,767 and then answers nothing; the widest table has 33 columns. 500 leaves room to grow.
export const CHUNK = 500;

export const withSourceId = <T extends { id: number }>(rows: T[]) => rows.map(({ id, ...row }) => ({ sourceId: id, ...row }));

export type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];

export async function clear(tx: Tx, userId: string) {
  // Two uploads by one user take turns; other users' don't wait.
  await tx.execute(sql`select pg_advisory_xact_lock(7341, hashtext(${userId}))`);
  for (const [table, owner] of SNAPSHOT) await tx.delete(table).where(eq(owner, userId));
}

/** Replaces this user's data with this backup, or changes nothing if any of it fails. Others' data isn't touched. */
export async function replaceSnapshot(db: Db, userId: string, b: ParsedBackup, now = new Date()) {
  await db.transaction((tx) => replaceSnapshotIn(tx, userId, b, now));
}

/** [replaceSnapshot] inside a transaction the caller holds. */
export async function replaceSnapshotIn(tx: Tx, userId: string, b: ParsedBackup, now = new Date()) {
  await clear(tx, userId);
  async function insert<T extends PgTable>(table: T, rows: object[]) {
    const owned = rows.map((r) => ({ ...r, userId })) as T["$inferInsert"][];
    for (let i = 0; i < owned.length; i += CHUNK) await tx.insert(table).values(owned.slice(i, i + CHUNK));
  }
  await insert(s.transactions, withSourceId(b.transactions));
  await insert(s.transactionSplits, withSourceId(b.splits));
  await insert(s.transactionGroups, withSourceId(b.groups));
  await insert(s.categories, withSourceId(b.categories));
  await insert(s.tags, withSourceId(b.tags));
  await insert(s.transactionTags, b.transactionTags);
  await insert(s.accountBalances, withSourceId(b.balances));
  await insert(s.cards, withSourceId(b.cards));
  await insert(s.profiles, withSourceId(b.profiles));
  await insert(s.merchantAliases, b.aliases);
  await insert(s.exchangeRates, withSourceId(b.rates));
  await insert(s.loans, withSourceId(b.loans));
  await insert(s.loanShares, withSourceId(b.loanShares));
  await tx.insert(s.importInfo).values({
    userId, importedAt: now, backupCreated: b.created, format: b.format, appVersion: b.appVersion,
    databaseVersion: b.databaseVersion, counts: b.counts, settings: b.settings,
  });
}

/** Deletes this user's data (not their account, and no one else's). */
export const deleteSnapshot = (db: Db, userId: string) => db.transaction((tx) => clear(tx, userId));

export async function getImportInfo(db: Db, userId: string) {
  return (await db.select().from(s.importInfo).where(eq(s.importInfo.userId, userId)).limit(1))[0] ?? null;
}
