import { readFileSync } from "node:fs";
import { openPglite } from "./db";
import { parseBackup } from "./import/parse";
import { replaceSnapshot } from "./import/store";

/** A fresh in-memory database with every migration applied. */
export const testDb = () => openPglite();

/** A fresh database holding fixtures/golden/backup.json, loaded through the real import. */
export async function goldenDb() {
  const db = await testDb();
  await replaceSnapshot(db, parseBackup(readFileSync("fixtures/golden/backup.json", "utf8")));
  return db;
}

/** fixtures/golden/expected.json: one case's figures. */
export function goldenFigures(name: string): Record<string, string> {
  const expected = JSON.parse(readFileSync("fixtures/golden/expected.json", "utf8")) as { cases: Record<string, { figures: Record<string, string> }> };
  const c = expected.cases[name];
  if (!c) throw new Error(`no golden case ${name}`);
  return c.figures;
}
