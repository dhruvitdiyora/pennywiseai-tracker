import "server-only";
import { sql } from "drizzle-orm";
import type { PgTable } from "drizzle-orm/pg-core";
import type { Db } from "../db";
import * as s from "../db/schema";
import type { ParsedBackup } from "./parse";

const SNAPSHOT: PgTable[] = [
  s.importInfo, s.transactions, s.transactionSplits, s.transactionGroups, s.categories, s.tags, s.transactionTags,
  s.accountBalances, s.cards, s.profiles, s.merchantAliases, s.exchangeRates, s.loans, s.loanShares,
];
const CHUNK = 1000; // Postgres takes 65,535 parameters a statement; the widest table has 29 columns

const withSourceId = <T extends { id: number }>(rows: T[]) => rows.map(({ id, ...row }) => ({ sourceId: id, ...row }));

type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];

async function clear(tx: Tx) {
  // Two uploads at once take turns.
  await tx.execute(sql`select pg_advisory_xact_lock(7341)`);
  for (const table of SNAPSHOT) await tx.delete(table);
}

/** Replaces everything with this backup, or changes nothing if any of it fails. */
export async function replaceSnapshot(db: Db, b: ParsedBackup, now = new Date()) {
  await db.transaction(async (tx) => {
    await clear(tx);
    async function insert<T extends PgTable>(table: T, rows: T["$inferInsert"][]) {
      for (let i = 0; i < rows.length; i += CHUNK) await tx.insert(table).values(rows.slice(i, i + CHUNK));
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
      importedAt: now, backupCreated: b.created, format: b.format, appVersion: b.appVersion,
      databaseVersion: b.databaseVersion, counts: b.counts, settings: b.settings,
    });
  });
}

export const deleteSnapshot = (db: Db) => db.transaction(clear);

export async function getImportInfo(db: Db) {
  return (await db.select().from(s.importInfo).limit(1))[0] ?? null;
}
