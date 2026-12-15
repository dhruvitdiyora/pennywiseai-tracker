import { readFileSync } from "node:fs";
import { and, eq } from "drizzle-orm";
import { beforeEach, describe, expect, it } from "vitest";
import type { SignedIn } from "../auth";
import type { Db } from "../db";
import * as s from "../db/schema";
import { getImportInfo } from "../import/store";
import { accountsView } from "../queries/accounts";
import { analyticsView } from "../queries/analytics";
import { loadBase } from "../queries/common";
import { homeView } from "../queries/home";
import { transactionList } from "../queries/transactions";
import { addUser, testDb } from "../testing";
import { FakePhone } from "./fake-phone";
import { DEFAULT_CATEGORIES, addAccount, startFresh } from "./start";
import { type EditError, addOptions, addTransaction, trashTransaction } from "./web";
import { handleAddAccount, handleStart } from "./web-api";

const A = "user-a", B = "user-b";
const NOW = new Date("2026-11-30T20:53:20Z"); // already 1 December in India
const LOCAL = "2026-12-01T02:23:20.000";
const IST = { currency: "INR", timeZone: "Asia/Kolkata" };
const err = async (p: Promise<unknown>) => { try { await p; } catch (e) { return e as EditError; } throw new Error("no error"); };
const spend = { amount: "250", currency: "INR", type: "EXPENSE", merchant: "Tea stall", category: "Food & Dining", dateTime: "2026-12-01T01:00", account: null as string | null, note: "" };
const savings = { type: "SAVINGS", bankName: "Alpha Bank", last4: "1111", balance: "1000.50", currency: "INR" };
const balances = async (db: Db) => (await accountsView(db, A))!.sections.flatMap((x) => x.accounts);
const rowsOf = (db: Db, tbl: string) => db.select().from(s.syncRows).where(and(eq(s.syncRows.userId, A), eq(s.syncRows.tbl, tbl)));

let db: Db;
beforeEach(async () => { db = await testDb(); await addUser(db, A); await addUser(db, B); });

describe("starting from zero", () => {
  it("keeps the app's own built-in categories", () => {
    const kt = readFileSync("../shared/src/commonMain/kotlin/com/pennywiseai/shared/data/bootstrap/DefaultCategoryData.kt", "utf8");
    const phone = [...kt.matchAll(/CategorySeed\("([^"]+)",\s*"([^"]+)",\s*(true|false)\)/g)].map((m) => [m[1], m[2], m[3] === "true"]);
    expect(DEFAULT_CATEGORIES).toEqual(phone);
  });

  it("lets a person with no phone and no backup add an expense, dated on their own clock", async () => {
    expect(await loadBase(db, A, NOW)).toBeNull();
    await startFresh(db, A, IST, LOCAL, NOW);
    expect(await homeView(db, A, {})).toMatchObject({ currency: "INR", recent: [] });
    expect((await addOptions(db, A)).categories).toHaveLength(DEFAULT_CATEGORIES.length);
    await addTransaction(db, A, spend, LOCAL, NOW);
    expect((await loadBase(db, A, NOW))!.today).toBe("2026-12-01");
    expect((await loadBase(db, A, NOW))!.fromElsewhere).toBe(false); // so no page says "As of"
    // The day still moves on by itself after an edit, and Home counts the expense in the new month.
    expect((await loadBase(db, A, new Date("2026-12-02T19:00:00Z")))!.today).toBe("2026-12-03");
    expect((await homeView(db, A, {}))!.recent.map((r) => r.merchant)).toEqual(["Tea stall"]);
    expect((await transactionList(db, A, { period: "all" }))!.rows).toHaveLength(1);
    expect(await analyticsView(db, A, {})).not.toBeNull();
    expect(await loadBase(db, B, NOW)).toBeNull();
  });

  it("refuses an unknown currency or time zone, a second start, and an account with a phone", async () => {
    expect((await err(startFresh(db, A, { ...IST, currency: "XYZ" }, LOCAL, NOW))).message).toBe("Pick a currency.");
    expect((await err(startFresh(db, A, { ...IST, timeZone: "Nowhere/Else" }, LOCAL, NOW))).message).toContain("time zone");
    expect(await getImportInfo(db, A)).toBeNull();
    await startFresh(db, A, IST, LOCAL, NOW);
    await addTransaction(db, A, spend, LOCAL, NOW);
    expect((await err(startFresh(db, A, IST, LOCAL, NOW))).status).toBe(409);
    expect((await transactionList(db, A, { period: "all" }))!.rows).toHaveLength(1);
    await FakePhone.paired(db, B);
    expect((await err(startFresh(db, B, IST, LOCAL, NOW))).status).toBe(409);
  });

  it("hands its data to a phone that joins later", async () => {
    await startFresh(db, A, IST, LOCAL, NOW);
    await addAccount(db, A, savings, LOCAL, NOW);
    await addTransaction(db, A, spend, LOCAL, NOW);
    const phone = await FakePhone.paired(db, A);
    await phone.pullAll();
    const held = (tbl: string) => [...phone.rows].filter(([k, v]) => k.startsWith(`${tbl}/`) && v).length;
    expect([held("categories"), held("profiles"), held("transactions"), held("account_balances"), held("preferences")]).toEqual([DEFAULT_CATEGORIES.length, 2, 1, 2, 1]);
  });
});

describe("adding an account", () => {
  beforeEach(() => startFresh(db, A, IST, LOCAL, NOW));

  it("keeps a balance that its transactions then move, and gives back on trash", async () => {
    expect(await addAccount(db, A, savings, LOCAL, NOW)).toEqual({ key: "Alpha Bank_1111" });
    expect((await rowsOf(db, "account_balances")).map((r) => [r.data!.sourceType, r.data!.timestamp]).sort())
      .toEqual([["MANUAL", "2026-12-01T02:23:20"], ["OPENING", "2026-12-01T02:23:19"]]);
    const later = new Date(NOW.getTime() + 60_000);
    const { id } = await addTransaction(db, A, { ...spend, account: "Alpha Bank_1111" }, "2026-12-01T02:24:20.000", later);
    expect((await balances(db)).map((a) => [a.label, String(a.balance)])).toEqual([[expect.stringContaining("Alpha Bank"), "750.50"]]);
    await trashTransaction(db, A, id, "2026-12-01T02:25:20.000", new Date(later.getTime() + 60_000));
    expect(String((await balances(db))[0]!.balance)).toBe("1000.50");
  });

  it("added again over entries it already has, counts them once, as the phone does (#1805)", async () => {
    await addAccount(db, A, savings, LOCAL, NOW);
    const later = new Date(NOW.getTime() + 60_000);
    const { id } = await addTransaction(db, A, { ...spend, account: "Alpha Bank_1111" }, "2026-12-01T02:24:20.000", later);
    // The account goes (deleted on a phone); its spend stays.
    await db.update(s.syncRows).set({ deleted: true })
      .where(and(eq(s.syncRows.userId, A), eq(s.syncRows.tbl, "account_balances")));
    const again = new Date(later.getTime() + 60_000);
    await addAccount(db, A, { ...savings, balance: "800" }, "2026-12-01T02:25:20.000", again);
    const live = (await rowsOf(db, "account_balances")).filter((r) => !r.deleted).map((r) => r.data!);
    // The 800 typed is after the 250 spend, so the opening is 1050.
    expect(live.map((r) => [r.sourceType, r.balance]).sort()).toEqual([["MANUAL", "800"], ["OPENING", "1050"]]);
    expect(String((await balances(db))[0]!.balance)).toBe("800");
    await trashTransaction(db, A, id, "2026-12-01T02:26:20.000", new Date(again.getTime() + 60_000));
    expect(String((await balances(db))[0]!.balance)).toBe("1050");
  });

  it("stores a card as what is owed, and cash and wallets without a number", async () => {
    await addAccount(db, A, { ...savings, type: "CREDIT", last4: "2222", balance: "300" }, LOCAL, NOW);
    await addAccount(db, A, { ...savings, type: "CASH", bankName: "Cash", last4: "", balance: "0500" }, LOCAL, NOW);
    await addAccount(db, A, { ...savings, type: "WALLET", bankName: "Beta Pay", last4: "", balance: "0" }, LOCAL, NOW);
    const rows = (await rowsOf(db, "account_balances")).map((r) => r.data!);
    expect(rows.filter((r) => r.accountLast4 === "2222")).toMatchObject([{ sourceType: "MANUAL", isCreditCard: true, balance: "300" }]);
    expect(new Set(rows.map((r) => r.accountLast4))).toEqual(new Set(["2222", "CASH", "WALLET"]));
    const total = (await accountsView(db, A))!.totals[0]!;
    expect([String(total.assets), String(total.cards), String(total.net)]).toEqual(["500", "300", "200"]);
  });

  it("says what is wrong, and never makes the same account twice", async () => {
    const no = async (over: object) => (await err(addAccount(db, A, { ...savings, ...over }, LOCAL, NOW))).message;
    expect(await no({ type: "LOAN" })).toBe("Pick the kind of account.");
    expect(await no({ bankName: "  " })).toContain("name");
    expect(await no({ last4: "" })).toContain("last 4 digits");
    expect(await no({ last4: "12" })).toContain("last 4 digits");
    expect(await no({ balance: "lots" })).toContain("number");
    expect(await no({ currency: "XYZ" })).toBe("Pick a currency.");
    expect(await rowsOf(db, "account_balances")).toHaveLength(0);
    await addAccount(db, A, savings, LOCAL, NOW);
    expect(await no({})).toBe("You already have that account.");
    expect((await err(addAccount(db, B, savings, LOCAL, NOW))).message).toContain("Start your account");
  });
});

describe("the routes", () => {
  const me: SignedIn = { id: A, name: A, email: `${A}@example.test`, role: "member" };
  const post = (body: object, headers: Record<string, string> = { "x-pennywise": "1" }) =>
    new Request("http://localhost/x", { method: "POST", body: JSON.stringify({ ...body, localNow: LOCAL }), headers });

  it("need a session and the site's header, and then save", async () => {
    expect((await handleStart(post(IST), db, null, NOW)).status).toBe(401);
    expect((await handleStart(post(IST, {}), db, me, NOW)).status).toBe(403);
    expect((await handleAddAccount(post(savings), db, null, NOW)).status).toBe(401);
    expect((await handleStart(post(IST), db, me, NOW)).status).toBe(200);
    expect((await handleAddAccount(post(savings), db, me, NOW)).status).toBe(200);
    expect((await handleAddAccount(post(savings), db, me, NOW)).status).toBe(409);
  });
});
