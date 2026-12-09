import { readFileSync } from "node:fs";
import { openPglite } from "./db";
import type { Db } from "./db";
import { user } from "./db/schema";
import { parseBackup } from "./import/parse";
import { replaceSnapshot } from "./import/store";

/** The made-up user the golden backup belongs to in tests. */
export const GOLDEN_USER = "golden-user";

/** A fresh in-memory database with every migration applied. */
export const testDb = () => openPglite();

/** Adds a made-up user (an @example.test address) and returns its id. */
export async function addUser(db: Db, id: string, role: "admin" | "member" = "member") {
  await db.insert(user).values({ id, name: `User ${id}`, email: `${id}@example.test`, role });
  return id;
}

/** fixtures/golden/backup.json, read through the real parser. */
export const goldenBackup = () => parseBackup(readFileSync("fixtures/golden/backup.json", "utf8"));

/** A fresh database holding fixtures/golden/backup.json for [GOLDEN_USER], loaded through the real import. */
export async function goldenDb() {
  const db = await testDb();
  await addUser(db, GOLDEN_USER, "admin");
  await replaceSnapshot(db, GOLDEN_USER, goldenBackup());
  return db;
}

/** fixtures/golden/expected.json: one case's figures. */
export function goldenFigures(name: string): Record<string, string> {
  const expected = JSON.parse(readFileSync("fixtures/golden/expected.json", "utf8")) as { cases: Record<string, { figures: Record<string, string> }> };
  const c = expected.cases[name];
  if (!c) throw new Error(`no golden case ${name}`);
  return c.figures;
}
