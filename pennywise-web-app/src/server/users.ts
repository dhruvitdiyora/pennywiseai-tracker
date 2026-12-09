import "server-only";
import { asc, count, eq, sql } from "drizzle-orm";
import type { Role } from "./auth";
import type { Db } from "./db";
import * as s from "./db/schema";
import { SNAPSHOT } from "./import/store";
import { forgetSnapshot } from "./queries/common";

export interface UserItem {
  id: string;
  name: string;
  email: string;
  role: Role;
  joined: Date;
  /** When they last loaded a backup; null if never. */
  lastImport: Date | null;
  transactions: number;
  /** Every stored row of theirs, all tables. */
  rows: number;
}

/** Everyone, oldest first, with how much data each has. For the admin page only. */
export async function listUsers(db: Db): Promise<UserItem[]> {
  const people = await db.select({
    id: s.user.id, name: s.user.name, email: s.user.email, role: s.user.role, joined: s.user.createdAt, lastImport: s.importInfo.importedAt,
  }).from(s.user).leftJoin(s.importInfo, eq(s.importInfo.userId, s.user.id)).orderBy(asc(s.user.createdAt), asc(s.user.id));
  const rows = new Map<string, number>();
  const transactions = new Map<string, number>();
  for (const [table, owner] of SNAPSHOT) {
    if (table === s.importInfo) continue;
    const counts = await db.select({ userId: owner, n: count() }).from(table).groupBy(owner);
    for (const c of counts) {
      rows.set(c.userId as string, (rows.get(c.userId as string) ?? 0) + c.n);
      if (table === s.transactions) transactions.set(c.userId as string, c.n);
    }
  }
  return people.map((p) => ({
    ...p, role: p.role === "admin" ? "admin" : "member", transactions: transactions.get(p.id) ?? 0, rows: rows.get(p.id) ?? 0,
  }));
}

export type DeleteResult = "deleted" | "not-found" | "self" | "last-admin" | "admin";

async function deleteLocked(db: Db, targetId: string, check: (target: { role: string }, admins: number) => DeleteResult | null): Promise<DeleteResult> {
  const result = await db.transaction(async (tx) => {
    // One delete at a time, so two admins deleting each other can't leave none.
    await tx.execute(sql`select pg_advisory_xact_lock(7342)`);
    const [target] = await tx.select({ role: s.user.role }).from(s.user).where(eq(s.user.id, targetId)).limit(1);
    if (!target) return "not-found" as const;
    const [{ n }] = await tx.select({ n: count() }).from(s.user).where(eq(s.user.role, "admin")) as [{ n: number }];
    const refused = check(target, n);
    if (refused) return refused;
    // Sessions, sign-in methods and every data row go with it (on delete cascade).
    await tx.delete(s.user).where(eq(s.user.id, targetId));
    return "deleted" as const;
  });
  if (result === "deleted") forgetSnapshot(db, targetId);
  return result;
}

/** An admin deletes someone else, with all their data. Never themself, never the last admin. */
export function deleteUser(db: Db, actorId: string, targetId: string): Promise<DeleteResult> {
  if (actorId === targetId) return Promise.resolve("self");
  return deleteLocked(db, targetId, (t, admins) => (t.role === "admin" && admins <= 1 ? "last-admin" : null));
}

/** A member deletes their own account and data. An admin can't (someone has to run the site). */
export function deleteOwnAccount(db: Db, userId: string): Promise<DeleteResult> {
  return deleteLocked(db, userId, (t) => (t.role === "admin" ? "admin" : null));
}

/** How this user can sign in: "credential" (email and password), "google". */
export async function signInMethods(db: Db, userId: string): Promise<string[]> {
  const rows = await db.select({ provider: s.account.providerId }).from(s.account).where(eq(s.account.userId, userId));
  return [...new Set(rows.map((r) => r.provider))].sort();
}
