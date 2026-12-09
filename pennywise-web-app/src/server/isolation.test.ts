import { readFileSync } from "node:fs";
import { eq, sql } from "drizzle-orm";
import { getTableConfig } from "drizzle-orm/pg-core";
import { beforeEach, describe, expect, it } from "vitest";
import { handleCreateInvite, handleDeleteSelf, handleDeleteUser, handleInviteForGoogle, handleRevokeInvite } from "./account-api";
import type { SignedIn } from "./auth";
import type { Db } from "./db";
import * as s from "./db/schema";
import { handleImport } from "./import/handler";
import { parseBackup } from "./import/parse";
import { SNAPSHOT, getImportInfo, replaceSnapshot } from "./import/store";
import { createInvite, listInvites } from "./invites";
import { accountDetail, accountsView } from "./queries/accounts";
import { analyticsView } from "./queries/analytics";
import { homeView } from "./queries/home";
import { transactionDetail, transactionList, transactionsCsv } from "./queries/transactions";
import { addUser, goldenBackup, testDb } from "./testing";
import { deleteOwnAccount, deleteUser, listUsers, signInMethods } from "./users";

// Two made-up users whose phones gave rows the same ids. A holds the golden backup; B a small
// one with a merchant and an account name A never has. Nothing of B's may reach A, and back.
const A = "user-a", B = "user-b", C = "user-c";
const B_MERCHANT = "Bravo Only Shop";
const B_BANK = "Bravo Bank";
const bBackup = () => parseBackup(JSON.stringify({
  _format: "PennyWise Backup v1.3",
  _created: "2026-11-20T08:00:00",
  database: {
    transactions: [7, 8, 9].map((id) => ({
      id, amount: "11.00", merchantName: B_MERCHANT, category: "Shopping", transactionType: "EXPENSE",
      dateTime: "2026-11-19T10:00:00", transactionHash: `b${id}`, bankName: B_BANK, accountNumber: "4242", currency: "CHF",
    })),
    account_balances: [{ id: 1, bankName: B_BANK, accountLast4: "4242", balance: "500", timestamp: "2026-11-19T10:00:00", currency: "CHF" }],
    categories: [{ id: 1, name: "Shopping", color: "#ffffff" }],
    tags: [{ id: 1, name: "bravo-tag" }],
    transaction_tag_cross_refs: [{ transactionId: 7, tagId: 1 }],
    merchant_aliases: [{ merchantName: B_MERCHANT, alias: "Bravo Alias" }],
  },
}));

const as = (id: string, role: "admin" | "member" = "member"): SignedIn => ({ id, name: id, email: `${id}@example.test`, role });
const req = (method: string, body?: object, headers: Record<string, string> = { "x-pennywise": "1" }) =>
  new Request("http://localhost/api/x", { method, body: body && JSON.stringify(body), headers: { "Content-Type": "application/json", ...headers } });

/** Every row a user owns, all tables, in a stable order. */
async function rowsOf(db: Db, userId: string) {
  const out: Record<string, unknown> = {};
  for (const [table, owner] of SNAPSHOT) {
    const name = getTableConfig(table).name;
    out[name] = (await db.execute(sql`select * from ${sql.identifier(name)} where ${owner} = ${userId} order by 1, 2`) as unknown as { rows: unknown[] }).rows;
  }
  return JSON.stringify(out);
}

let db: Db;
beforeEach(async () => {
  db = await testDb();
  await addUser(db, A, "admin");
  await addUser(db, B);
  await addUser(db, C);
  await replaceSnapshot(db, A, goldenBackup());
  await replaceSnapshot(db, B, bBackup());
});

describe("each user sees only their own data", () => {
  const all = { profile: "all", period: "all" };

  it("in the transaction list, detail and CSV", async () => {
    const a = (await transactionList(db, A, all))!;
    const b = (await transactionList(db, B, all))!;
    expect(a.rows.some((r) => r.merchant.includes("Bravo"))).toBe(false);
    expect(b.rows.map((r) => r.id).sort()).toEqual([7, 8, 9]);
    expect(b.rows.every((r) => r.merchant === "Bravo Alias")).toBe(true);
    expect(b.options.tags).toEqual(["bravo-tag"]);
    expect(a.options.tags).not.toContain("bravo-tag");

    // Same phone id, two users: each gets their own row.
    expect((await transactionDetail(db, A, 7))!.tx.merchantName).not.toBe(B_MERCHANT);
    const bDetail = (await transactionDetail(db, B, 7))!;
    expect(bDetail.tx.merchantName).toBe(B_MERCHANT);
    expect(bDetail.tags).toEqual(["bravo-tag"]);
    expect(bDetail.merchantAlias).toBe("Bravo Alias");
    // An id only A has is not B's to see.
    const onlyA = a.rows.map((r) => r.id).find((id) => ![7, 8, 9].includes(id))!;
    expect(await transactionDetail(db, B, onlyA)).toBeNull();

    expect(await transactionsCsv(db, A, all)).not.toContain("Bravo");
    expect(await transactionsCsv(db, B, all)).toContain(B_MERCHANT);
  });

  it("on Home, Accounts and Analytics", async () => {
    const homeA = (await homeView(db, A, { profile: "all" }))!;
    expect(homeA.accounts.some((x) => x.label.includes(B_BANK))).toBe(false);
    expect(homeA.recent.some((r) => r.merchant.includes("Bravo"))).toBe(false);
    const homeB = (await homeView(db, B, { profile: "all" }))!;
    expect(homeB.accounts.map((x) => x.label)).toEqual([`${B_BANK} ••4242`]);
    expect(homeB.currencies).toEqual(["CHF"]);

    expect((await accountsView(db, A))!.sections.flatMap((x) => x.accounts).some((x) => x.bankName === B_BANK)).toBe(false);
    expect((await accountsView(db, B))!.count).toBe(1);
    expect(await accountDetail(db, A, `${B_BANK}_4242`)).toBeNull();
    expect((await accountDetail(db, B, `${B_BANK}_4242`))!.count).toBe(3);

    const anA = (await analyticsView(db, A, { period: "12m", profile: "all" }))!;
    expect(anA.summary.merchants.some((m) => m.name.includes("Bravo"))).toBe(false);
    expect(anA.currencies).not.toContain("CHF");
  });

  it("and someone with nothing imported sees nothing, though others have data", async () => {
    expect(await homeView(db, C)).toBeNull();
    expect(await transactionList(db, C, all)).toBeNull();
    expect(await transactionDetail(db, C, 7)).toBeNull();
    expect(await accountsView(db, C)).toBeNull();
    expect(await analyticsView(db, C)).toBeNull();
    expect((await transactionsCsv(db, C, all)).trim().split("\r\n")).toHaveLength(1);
    expect(await getImportInfo(db, C)).toBeNull();
  });
});

describe("one user's changes never touch another's data", () => {
  it("an import replaces only the importer's rows", async () => {
    const before = await rowsOf(db, A);
    const r = await handleImport(new Request("http://localhost/api/import", { method: "POST", body: readFileSync("fixtures/v1.3.json", "utf8"), headers: { "x-pennywise": "1" } }), db, B);
    expect(r.status).toBe(200);
    expect(await rowsOf(db, A)).toBe(before);
    expect((await transactionList(db, B, { profile: "all", period: "all" }))!.rows.some((x) => x.merchant === B_MERCHANT)).toBe(false);
  });

  it("delete-all deletes only the caller's rows", async () => {
    const before = await rowsOf(db, A);
    expect((await handleImport(new Request("http://localhost/api/import", { method: "DELETE", headers: { "x-pennywise": "1" } }), db, B)).status).toBe(200);
    expect(await rowsOf(db, A)).toBe(before);
    expect(await rowsOf(db, B)).toBe(await rowsOf(db, "nobody"));
    expect(await homeView(db, B)).toBeNull();
  });

  it("deleting a user takes all their rows and no one else's", async () => {
    const before = await rowsOf(db, A);
    await transactionList(db, B, {}); // B's copy is now in memory
    expect(await deleteUser(db, A, B)).toBe("deleted");
    expect(await rowsOf(db, A)).toBe(before);
    expect(await rowsOf(db, B)).toBe(await rowsOf(db, "nobody"));
    expect(await db.select().from(s.user).where(eq(s.user.id, B))).toEqual([]);
    expect(await transactionList(db, B, {})).toBeNull(); // not served from memory
  });
});

describe("deleting accounts", () => {
  it("an admin can't delete themself or the last admin", async () => {
    expect(await deleteUser(db, A, A)).toBe("self");
    expect(await deleteUser(db, C, A)).toBe("last-admin");
    await db.update(s.user).set({ role: "admin" }).where(eq(s.user.id, C));
    expect(await deleteUser(db, C, A)).toBe("deleted");
    expect(await deleteUser(db, C, "no-such-user")).toBe("not-found");
  });

  it("a member can delete their own account; an admin can't", async () => {
    expect(await deleteOwnAccount(db, A)).toBe("admin");
    expect(await deleteOwnAccount(db, B)).toBe("deleted");
    expect(await rowsOf(db, B)).toBe(await rowsOf(db, "nobody"));
    expect((await db.select().from(s.user)).map((u) => u.id).sort()).toEqual([A, C]);
  });

  it("through the routes, only an admin deletes others, and only with the site's header", async () => {
    expect((await handleDeleteUser(req("DELETE"), db, null, B)).status).toBe(401);
    expect((await handleDeleteUser(req("DELETE"), db, as(C), B)).status).toBe(404);
    expect((await handleDeleteUser(req("DELETE", undefined, {}), db, as(A, "admin"), B)).status).toBe(403);
    expect((await handleDeleteUser(req("DELETE"), db, as(A, "admin"), A)).status).toBe(409);
    expect(await rowsOf(db, B)).not.toBe(await rowsOf(db, "nobody"));
    expect((await handleDeleteUser(req("DELETE"), db, as(A, "admin"), B)).status).toBe(200);
    expect(await rowsOf(db, B)).toBe(await rowsOf(db, "nobody"));

    expect((await handleDeleteSelf(req("DELETE"), db, null)).status).toBe(401);
    expect((await handleDeleteSelf(req("DELETE", undefined, {}), db, as(C))).status).toBe(403);
    expect((await handleDeleteSelf(req("DELETE"), db, as(A, "admin"))).status).toBe(409);
    expect((await handleDeleteSelf(req("DELETE"), db, as(C))).status).toBe(200);
    expect((await db.select().from(s.user)).map((u) => u.id)).toEqual([A]);
  });
});

describe("the admin page's data", () => {
  it("counts each user's rows, and lists sign-in methods per user", async () => {
    const users = await listUsers(db);
    expect(users.map((u) => [u.id, u.role])).toEqual([[A, "admin"], [B, "member"], [C, "member"]]);
    const b = users.find((u) => u.id === B)!;
    expect(b.transactions).toBe(3);
    expect(b.rows).toBe(3 + 1 + 1 + 1 + 1 + 1); // transactions, balance, category, tag, tag link, alias
    expect(b.lastImport).not.toBeNull();
    expect(users.find((u) => u.id === C)!).toMatchObject({ transactions: 0, rows: 0, lastImport: null });
    expect(users.find((u) => u.id === A)!.transactions).toBe((await db.select().from(s.transactions).where(eq(s.transactions.userId, A))).length);

    await db.insert(s.account).values({ id: "acc-1", accountId: "g-1", providerId: "google", userId: B });
    expect(await signInMethods(db, B)).toEqual(["google"]);
    expect(await signInMethods(db, C)).toEqual([]);
  });
});

describe("invite routes", () => {
  it("only an admin makes and revokes invites; the link carries a token that's stored hashed", async () => {
    expect((await handleCreateInvite(req("POST", {}), db, null)).status).toBe(401);
    expect((await handleCreateInvite(req("POST", {}), db, as(B))).status).toBe(404);
    expect((await handleCreateInvite(req("POST", {}, {}), db, as(A, "admin"))).status).toBe(403);
    const r = await handleCreateInvite(req("POST", { note: "  for C  ", days: 99 }), db, as(A, "admin"));
    expect(r.status).toBe(200);
    const { id, link, expiresAt } = (await r.json()) as { id: string; link: string; expiresAt: string };
    const token = link.split("/invite/")[1]!;
    expect(token).toMatch(/^[A-Za-z0-9_-]{43}$/);
    const [row] = await db.select().from(s.invite).where(eq(s.invite.id, id));
    expect(row!.note).toBe("for C");
    expect(JSON.stringify(row)).not.toContain(token);
    expect(new Date(expiresAt).getTime() - row!.createdAt.getTime()).toBe(30 * 24 * 3600 * 1000); // capped

    expect((await handleRevokeInvite(req("DELETE"), db, as(B), id)).status).toBe(404);
    expect((await handleRevokeInvite(req("DELETE"), db, as(A, "admin"), id)).status).toBe(200);
    expect((await handleRevokeInvite(req("DELETE"), db, as(A, "admin"), id)).status).toBe(409);
    expect((await listInvites(db)).map((i) => i.status)).toEqual(["revoked"]);
  });

  it("keeps a good invite in a short-lived HttpOnly cookie for Google, and a bad one in nothing", async () => {
    const { token } = await createInvite(db, A);
    const ok = await handleInviteForGoogle(req("POST", { token }), db);
    expect(ok.status).toBe(200);
    const cookie = ok.headers.get("set-cookie")!;
    expect(cookie).toContain(`pw_invite=${token}`);
    expect(cookie).toMatch(/HttpOnly/);
    expect(cookie).toMatch(/Path=\/api\/auth/);
    expect(cookie).toMatch(/Max-Age=900/);
    for (const bad of [{ token: "x".repeat(43) }, {}, { token: 5 }]) {
      const r = await handleInviteForGoogle(req("POST", bad), db);
      expect(r.status).toBe(403);
      expect(r.headers.get("set-cookie")).toBeNull();
    }
    expect((await handleInviteForGoogle(req("POST", { token }, {}), db)).status).toBe(403);
  });
});
