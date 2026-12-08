import "server-only";
import path from "node:path";
import { drizzle as drizzlePg } from "drizzle-orm/node-postgres";
import type { PgDatabase, PgQueryResultHKT } from "drizzle-orm/pg-core";
import * as schema from "./schema";

export type Db = PgDatabase<PgQueryResultHKT, typeof schema>;

const migrationsFolder = path.join(process.cwd(), "drizzle");

/** PGlite in `dir`, or in memory without one. Development and tests only. */
export async function openPglite(dir?: string): Promise<Db> {
  const { PGlite } = await import("@electric-sql/pglite");
  const { drizzle } = await import("drizzle-orm/pglite");
  const { migrate } = await import("drizzle-orm/pglite/migrator");
  const db = drizzle(new PGlite(dir), { schema });
  await migrate(db, { migrationsFolder });
  return db as unknown as Db;
}

async function open(): Promise<Db> {
  const url = process.env.DATABASE_URL;
  if (!url) {
    if (process.env.NODE_ENV === "production") throw new Error("DATABASE_URL is required in production");
    return openPglite(process.env.PGLITE_DIR || ".pgdata");
  }
  const { migrate } = await import("drizzle-orm/node-postgres/migrator");
  const db = drizzlePg(url, { schema });
  await migrate(db, { migrationsFolder });
  return db as unknown as Db;
}

// One connection per process: dev reloads modules, and PGlite's folder allows one opener.
const store = globalThis as unknown as { pennywiseDb?: Promise<Db> };

export function getDb(): Promise<Db> {
  store.pennywiseDb ??= open().catch((e) => {
    store.pennywiseDb = undefined; // let the next request retry
    throw e;
  });
  return store.pennywiseDb;
}
