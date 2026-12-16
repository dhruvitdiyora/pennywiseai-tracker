import { readFileSync } from "node:fs";
import { personKey } from "@/core/people";
import { and, eq } from "drizzle-orm";
import { beforeEach, describe, expect, it } from "vitest";
import type { SignedIn } from "../auth";
import type { Db } from "../db";
import * as s from "../db/schema";
import { accountsView } from "../queries/accounts";
import { homeView } from "../queries/home";
import { addUser, testDb } from "../testing";
import { deleteOwnAccount } from "../users";
import { type ActivityItem, KEEP_DAYS, activityDevices, activityList, changedFields, entriesOf } from "./activity";
import { handleActivity, handleActivityAct, handleSiteActivityAct } from "./activity-api";
import { type Change, FakePhone } from "./fake-phone";
import { deleteData, importBackup } from "./seed";
import { seedSyncId } from "./tables";
import { redoActivity, undoActivity } from "./undo";
import { EditError, addTransaction, editCategory, editTransaction, restoreTransaction, settlePerson, trashTransaction } from "./web";

/** The activity log: what is recorded, how it is grouped, and Undo / Redo of each kind. Made-up data only. */

const A = "user-a", B = "user-b";
const T0 = 1_796_000_000_000; // 2026-11-30T00:53:20Z
const at = (ms = 0) => new Date(T0 + ms);
const LOCAL = "2026-11-30T06:23:20.000";
type Root = { database: Record<string, Record<string, unknown>[]> };
const golden = () => JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as Root;
const goldenRow = (tbl: string, id: number) => golden().database[tbl]!.find((r) => r.id === id)!;
const txId = (id: number) => seedSyncId("transactions", String(id));
const as = (id: string): SignedIn => ({ id, name: id, email: `${id}@example.test`, role: "member" });
const err = async (p: Promise<unknown>) => { try { await p; } catch (e) { return e as EditError; } throw new Error("no error"); };

const list = async (userId = A, f = {}) => (await activityList(db, userId, f)).entries;
const latest = async (userId = A) => (await list(userId))[0]!;

/** What the pages show: Home's figures and every account's balance. */
async function figures(userId = A) {
  const home = (await homeView(db, userId))!;
  const v = (await accountsView(db, userId))!;
  const accounts = [...v.sections.flatMap((x) => x.accounts), ...v.notCounted, ...v.archived, ...v.ignored]
    .map((a) => `${a.bankName}/${a.last4}=${String(a.balance)}`).sort();
  return JSON.stringify({ home: home.figures, accounts });
}

let db: Db;
beforeEach(async () => {
  db = await testDb();
  await addUser(db, A);
  await addUser(db, B);
  await importBackup(db, A, golden(), at(-1000));
  await importBackup(db, B, golden(), at(-1000));
});

describe("recording", () => {
  it("an import is one line without Undo", async () => {
    const all = await list();
    expect(all).toHaveLength(1);
    expect(all[0]).toMatchObject({ kind: "bulk", action: "imported", undo: "none", deviceId: null, info: { transactions: 53 } });
  });

  it("an edit on the site: one entry with only the fields that changed, before and after, by the website", async () => {
    await editTransaction(db, A, 2, { category: "Food", description: "Weekly shop" }, LOCAL, at());
    const e = await latest();
    expect(e).toMatchObject({
      kind: "change", action: "changed", tbl: "transactions", syncId: txId(2), label: "FreshMart", deviceId: null, deviceName: null, fromSms: false, undo: "available",
      info: { amount: "1200.50", currency: "INR", fields: { category: ["Groceries", "Food"], description: [null, "Weekly shop"] } },
      row: { pageId: 2, trashed: false },
    });
    expect(Object.keys(e.info.fields as object)).toEqual(["category", "description"]); // no updatedAt
  });

  it("trashing writes balance rows too, but they follow the entry and are never listed alone", async () => {
    await trashTransaction(db, A, 2, LOCAL, at());
    const all = await list();
    expect(all.map((e) => `${e.kind}/${e.action}/${e.tbl}`)).toEqual(["delete/trashed/transactions", "bulk/imported/backup"]);
    expect(all[0]!.info.also).toEqual(["balance"]);
    expect(all[0]!.row).toEqual({ pageId: 2, trashed: true });
  });

  it("a phone's push: one entry per transaction, SMS ones marked, the phone's name kept after it is gone", async () => {
    const phone = await FakePhone.paired(db, A, "Pixel 9");
    await phone.pullAll(); // not a first sync any more
    const changes: Change[] = [
      { tbl: "transactions", syncId: "11111111-1111-4111-8111-111111111111", op: "upsert", changedAt: T0, data: { ...goldenRow("transactions", 2), id: 900, transactionHash: "h900", smsBody: "Made-up bank text", smsSender: "AX-BANK" } },
      { tbl: "transactions", syncId: "22222222-2222-4222-8222-222222222222", op: "upsert", changedAt: T0, data: { ...goldenRow("transactions", 2), id: 901, transactionHash: "h901", merchantName: "Corner Cafe", smsBody: null, smsSender: null } },
      { tbl: "transactions", syncId: txId(3), op: "upsert", changedAt: T0, data: { ...goldenRow("transactions", 3), merchantName: "Web Store Ltd" } },
    ];
    expect((await phone.push(changes, { seenRev: phone.since }, "batch-1", at())).status).toBe(200);
    const all = await list();
    // Newest first; one batch shares a time, so the last change of the batch comes first.
    expect(all.slice(0, 3).map((e) => [e.action, e.label, e.fromSms, e.deviceName])).toEqual([
      ["changed", "Web Store Ltd", false, "Pixel 9"], ["added", "Corner Cafe", false, "Pixel 9"], ["added", "FreshMart", true, "Pixel 9"],
    ]);
    // SMS text is never copied into the log.
    const raw = await db.select({ info: s.activityEntries.info }).from(s.activityEntries).where(eq(s.activityEntries.userId, A));
    expect(JSON.stringify(raw)).not.toContain("Made-up bank text");
    expect(JSON.stringify(raw)).not.toContain("AX-BANK");
    // The filter hides SMS ones; the device filter and the device list read the log.
    expect((await list(A, { hideSms: true })).some((e) => e.fromSms)).toBe(false);
    expect((await list(A, { device: phone.deviceId })).length).toBe(3);
    expect((await list(A, { device: "web" })).length).toBe(1);
    await phone.unpair();
    expect(await activityDevices(db, A)).toEqual([{ id: phone.deviceId, name: "Pixel 9" }]);
    expect((await latest()).deviceName).toBe("Pixel 9");
  });

  it("a batch sent twice, or the same content again, is logged once; a losing change isn't logged", async () => {
    const phone = await FakePhone.paired(db, A, "Pixel 9");
    await phone.pullAll();
    const change: Change = { tbl: "transactions", syncId: txId(3), op: "upsert", changedAt: T0, data: { ...goldenRow("transactions", 3), category: "Food" } };
    await phone.push([change], { seenRev: phone.since }, "same-batch", at());
    await phone.push([change], { seenRev: phone.since }, "same-batch", at(10));
    await phone.push([change], { seenRev: phone.since }, "other-batch", at(20)); // same content: no new rev
    await phone.push([{ ...change, changedAt: T0 - 5000, data: { ...change.data, category: "Others" } }], { seenRev: phone.since }, "old-batch", at(30)); // stale
    expect((await list()).filter((e) => e.kind === "change")).toHaveLength(1);
  });

  it("a category rename is one entry, however many rows named it", async () => {
    const before = (await list()).length;
    const r = await editCategory(db, A, 2, { name: "Daily shop", color: "#888888", isIncome: false }, LOCAL, at());
    expect(r.moved).toBeGreaterThan(1);
    const all = await list();
    expect(all.length).toBe(before + 1);
    expect(all[0]).toMatchObject({ tbl: "categories", action: "changed", label: "Daily shop", info: { fields: { name: ["Groceries", "Daily shop"] } } });
    expect(all[0]!.info.followers).toBe(r.moved);
  });

  it("a phone's first sync is one summary line, across its batches; so is a push of more than 100 entries", async () => {
    const phone = await FakePhone.paired(db, A, "Pixel 9");
    const root = golden();
    for (const t of root.database.transactions!) t.note = "x"; // something new in every row
    await phone.pushBackup(root, 40, T0);
    const bulk = (await list()).filter((e) => e.kind === "bulk" && e.action === "synced");
    expect(bulk).toHaveLength(1);
    expect(bulk[0]).toMatchObject({ deviceName: "Pixel 9", undo: "none", info: { first: true, transactions: 53 } });
    expect((await list()).filter((e) => e.kind !== "bulk")).toHaveLength(0);

    await phone.pullAll();
    const many: Change[] = Array.from({ length: 101 }, (_, i) => ({
      tbl: "transactions", syncId: `33333333-3333-4333-8333-${String(i).padStart(12, "0")}`, op: "upsert", changedAt: T0,
      data: { ...goldenRow("transactions", 2), id: 1000 + i, transactionHash: `m${i}` },
    }));
    // pushBackup stamps the real clock; an hour later is past the merge window: a new line.
    await phone.push(many, { seenRev: phone.since }, undefined, new Date(Date.now() + 60 * 60_000));
    const lines = (await list()).filter((e) => e.kind === "bulk" && e.action === "synced");
    expect(lines).toHaveLength(2);
    expect(lines[0]!.info).toMatchObject({ rows: 101, transactions: 101, first: false });
  });

  it("is private: one user never sees, filters or undoes another's", async () => {
    await editTransaction(db, A, 2, { category: "Food" }, LOCAL, at());
    const mine = await latest(A);
    expect((await list(B)).some((e) => e.id === mine.id)).toBe(false);
    expect((await err(undoActivity(db, B, mine.id, LOCAL, at(1)))).status).toBe(404);
    const res = await handleSiteActivityAct(new Request("http://localhost/x", { method: "POST", headers: { "x-pennywise": "1" }, body: "{}" }), db, as(B), String(mine.id), "undo", at(1));
    expect(res.status).toBe(404);
    expect((await latest(A)).undo).toBe("available");
  });

  it("keeps a year: older entries go at the next write", async () => {
    await editTransaction(db, A, 2, { category: "Food" }, LOCAL, at());
    const old = await latest();
    await db.update(s.activityEntries).set({ at: new Date(T0 - (KEEP_DAYS + 1) * 86_400_000) }).where(eq(s.activityEntries.id, old.id));
    await editTransaction(db, A, 2, { category: "Shopping" }, LOCAL, at(1));
    expect((await list()).some((e) => e.id === old.id)).toBe(false);
  });

  it("Delete my data clears it; deleting the user removes it", async () => {
    await editTransaction(db, A, 2, { category: "Food" }, LOCAL, at());
    await deleteData(db, A);
    expect(await list(A)).toHaveLength(0);
    await editTransaction(db, B, 2, { category: "Food" }, LOCAL, at());
    expect(await deleteOwnAccount(db, B)).toBe("deleted");
    expect(await db.select().from(s.activityEntries).where(eq(s.activityEntries.userId, B))).toHaveLength(0);
  });

  it("changedFields leaves bookkeeping out, and entriesOf skips follow-only rows", () => {
    expect(changedFields({ a: 1, updatedAt: "x", smsBody: "s" }, { a: 2, updatedAt: "y", smsBody: "t" })).toEqual({ a: [1, 2] });
    const t = { ...goldenRow("transactions", 2) };
    const moneyBackOnly = entriesOf([{ tbl: "transactions", syncId: txId(2), before: { deleted: false, data: t }, after: { deleted: false, data: { ...t, refundedTotal: "5", updatedAt: "now" } } }]);
    expect(moneyBackOnly).toEqual([]);
    const other = entriesOf([{ tbl: "exchange_rates", syncId: txId(2), before: null, after: { deleted: false, data: { rate: 1 } } }]);
    expect(other).toEqual([]);
  });
});

describe("undo and redo", () => {
  it("a field change: puts back only those fields; Redo makes it again; the figures follow", async () => {
    const start = await figures();
    await editTransaction(db, A, 2, { category: "Food", excludedFromAnalytics: true }, LOCAL, at());
    const changed = await figures();
    expect(changed).not.toBe(start);
    const e = await latest();

    const undo = (await undoActivity(db, A, e.id, LOCAL, at(1)))!;
    expect(undo).toMatchObject({ undoOf: e.id, action: "changed", info: { fields: { category: ["Food", "Groceries"], excludedFromAnalytics: [true, false] } } });
    expect(await figures()).toBe(start);
    const row = (await db.select().from(s.syncRows).where(and(eq(s.syncRows.userId, A), eq(s.syncRows.syncId, txId(2)))))[0]!;
    expect(row.data).toMatchObject({ category: "Groceries", excludedFromAnalytics: false, description: goldenRow("transactions", 2).description ?? null });
    expect(row.deviceId).toBeNull();
    const undone = (await list()).find((x) => x.id === e.id)!;
    expect(undone).toMatchObject({ undo: "undone", undoneBy: undo.id });
    expect((await list()).find((x) => x.id === undo.id)!.undo).toBe("none"); // Redo lives on the entry it undid

    expect((await err(undoActivity(db, A, e.id, LOCAL, at(2)))).message).toMatch(/undone already/);
    const redo = (await redoActivity(db, A, e.id, LOCAL, at(2)))!;
    expect(redo.undoOf).toBe(undo.id);
    expect(await figures()).toBe(changed);
    expect((await list()).find((x) => x.id === e.id)!.undo).toBe("available");
    // And undo again after the redo.
    await undoActivity(db, A, e.id, LOCAL, at(3));
    expect(await figures()).toBe(start);
  });

  it("an added transaction (with an account): Undo moves it to trash and the balance goes back; Redo restores it", async () => {
    const start = await figures();
    await addTransaction(db, A, { amount: "500", currency: "INR", type: "EXPENSE", merchant: "Example Shop", category: "Food", dateTime: "2026-11-29T10:15", account: "Alpha Bank_1111", note: "" }, LOCAL, at());
    const added = await figures();
    const e = await latest();
    expect(e).toMatchObject({ kind: "add", action: "added", label: "Example Shop", undo: "available", info: { amount: "500", currency: "INR", also: ["balance"] } });
    expect(e.row!.pageId).toBeLessThan(0);

    const u = (await undoActivity(db, A, e.id, LOCAL, at(1)))!;
    expect(u).toMatchObject({ action: "trashed", undoOf: e.id });
    expect(await figures()).toBe(start);
    await redoActivity(db, A, e.id, LOCAL, at(2));
    expect(await figures()).toBe(added);
  });

  it("a trashed transaction: Undo restores it, with its balance; Redo trashes it again", async () => {
    const start = await figures();
    await trashTransaction(db, A, 2, LOCAL, at());
    const trashed = await figures();
    const e = await latest();
    await undoActivity(db, A, e.id, LOCAL, at(1));
    expect(await figures()).toBe(start);
    expect((await latest()).action).toBe("restored");
    await redoActivity(db, A, e.id, LOCAL, at(2));
    expect(await figures()).toBe(trashed);
  });

  it("a restored transaction: Undo trashes it again", async () => {
    await trashTransaction(db, A, 2, LOCAL, at());
    const trashed = await figures();
    await restoreTransaction(db, A, 2, LOCAL, at(1));
    const e = await latest();
    expect(e.action).toBe("restored");
    await undoActivity(db, A, e.id, LOCAL, at(2));
    expect(await figures()).toBe(trashed);
  });

  it("a category rename: Undo names it back everywhere; the figures are as before", async () => {
    const start = await figures();
    await editCategory(db, A, 2, { name: "Daily shop", color: "#00AA00", isIncome: false }, LOCAL, at());
    const e = await latest();
    await undoActivity(db, A, e.id, LOCAL, at(1));
    expect(await figures()).toBe(start);
    const cat = (await db.select().from(s.syncRows).where(and(eq(s.syncRows.userId, A), eq(s.syncRows.syncId, seedSyncId("categories", "2")))))[0]!;
    expect(cat.data).toMatchObject({ name: "Groceries", color: "#888888" }); // the colour exactly as it was
    const named = await db.select().from(s.syncRows).where(and(eq(s.syncRows.userId, A), eq(s.syncRows.tbl, "transactions")));
    expect(named.some((r) => r.data?.category === "Daily shop")).toBe(false);
    expect((await latest()).info.followers).toBeGreaterThan(0);
  });

  it("settling up: Undo opens the loans again", async () => {
    const start = await figures();
    const loan = goldenRow("loans", 12);
    await settlePerson(db, A, personKey(typeof loan.personId === "number" ? loan.personId : null, String(loan.personName)), LOCAL, at());
    const settled = (await list()).filter((x) => x.tbl === "loans" && x.action === "changed");
    expect(settled.length).toBeGreaterThan(0);
    for (const e of settled) {
      expect(e.undo).toBe("available");
      await undoActivity(db, A, e.id, LOCAL, at(1));
    }
    expect(await figures()).toBe(start);
  });

  it("refuses, saying why: changed again since, in the trash, split, view-only kinds, a summary, after an import", async () => {
    await editTransaction(db, A, 2, { category: "Food" }, LOCAL, at());
    const first = await latest();
    await editTransaction(db, A, 2, { category: "Shopping" }, LOCAL, at(1));
    expect((await err(undoActivity(db, A, first.id, LOCAL, at(2)))).message).toMatch(/changed again since: it is “Shopping” now/);

    const second = await latest();
    await trashTransaction(db, A, 2, LOCAL, at(3));
    expect((await err(undoActivity(db, A, second.id, LOCAL, at(4)))).message).toMatch(/in the trash/);

    // A phone's amount change is view only.
    const phone = await FakePhone.paired(db, A, "Pixel 9");
    await phone.pullAll();
    await phone.push([{ tbl: "transactions", syncId: txId(3), op: "upsert", changedAt: T0 + 10, data: { ...goldenRow("transactions", 3), amount: "50" } }], { seenRev: phone.since }, undefined, at(10));
    const amount = await latest();
    expect(amount.undo).toBe("none");
    expect(amount.reason).toMatch(/amount/i);
    expect((await err(undoActivity(db, A, amount.id, LOCAL, at(11)))).status).toBe(409);

    // An add whose row is split with people now.
    await phone.push([{ tbl: "transactions", syncId: "44444444-4444-4444-8444-444444444444", op: "upsert", changedAt: T0 + 20, data: { ...goldenRow("transactions", 2), id: 950, transactionHash: "h950" } }], { seenRev: phone.since }, undefined, at(20));
    const add = await latest();
    await phone.push([{ tbl: "transactions", syncId: "44444444-4444-4444-8444-444444444444", op: "upsert", changedAt: T0 + 30, data: { ...goldenRow("transactions", 2), id: 950, transactionHash: "h950", lentSharesTotal: "100" } }], { seenRev: phone.since }, undefined, at(30));
    expect((await err(undoActivity(db, A, add.id, LOCAL, at(31)))).message).toMatch(/split with people/);

    const imported = (await list()).find((e) => e.action === "imported")!;
    expect((await err(undoActivity(db, A, imported.id, LOCAL, at(32)))).message).toMatch(/summary/);

    // Once the data is replaced by an import, older entries can't be undone.
    await phone.unpair();
    await importBackup(db, A, golden(), at(40));
    const old = (await list()).find((e) => e.id === add.id)!;
    expect(old.undo).toBe("none");
    expect(old.reason).toMatch(/import/);
    expect((await err(undoActivity(db, A, add.id, LOCAL, at(41)))).message).toMatch(/import/);
  });
});

describe("the phone's endpoints", () => {
  const get = (phone: FakePhone | null, q = "") => handleActivity(new Request(`http://localhost/api/sync/activity${q}`, { headers: phone ? { Authorization: `Bearer ${phone.token}` } : {} }), db, at(100));
  const act = (phone: FakePhone, id: number | string, what: "undo" | "redo", body = "{}") =>
    handleActivityAct(new Request(`http://localhost/api/sync/activity/${id}/${what}`, { method: "POST", headers: { Authorization: `Bearer ${phone.token}` }, body }), db, String(id), what, at(200));

  it("lists with pages and filters, and needs the token", async () => {
    const phone = await FakePhone.paired(db, A, "Pixel 9");
    expect((await get(null)).status).toBe(401);
    for (let i = 0; i < 3; i++) await editTransaction(db, A, 2, { description: `n${i}` }, LOCAL, at(i));
    const r = await get(phone, "?limit=2");
    const body = (await r.json()) as { entries: ActivityItem[]; hasMore: boolean; nextBefore: number };
    expect(r.status).toBe(200);
    expect(r.headers.get("cache-control")).toBe("no-store");
    expect(body.entries).toHaveLength(2);
    expect(body.hasMore).toBe(true);
    const next = (await (await get(phone, `?limit=2&before=${body.nextBefore}`)).json()) as { entries: ActivityItem[]; hasMore: boolean };
    expect(next.entries.map((e) => e.action)).toEqual(["changed", "imported"]);
    expect(next.hasMore).toBe(false);
    const changes = (await (await get(phone, `?kind=change&tbl=transactions&syncId=${txId(2).toUpperCase()}`)).json()) as { entries: ActivityItem[] };
    expect(changes.entries).toHaveLength(3);
    expect((await get(phone, "?kind=nope")).status).toBe(400);
    expect((await get(phone, "?limit=x")).status).toBe(400);
    expect((await get(phone, "?syncId=nope")).status).toBe(400);
  });

  it("undo and redo from the phone: logged as that phone, and a paired phone gets the change in one pull", async () => {
    const phone = await FakePhone.paired(db, A, "Pixel 9");
    await phone.pullAll();
    await editTransaction(db, A, 2, { category: "Food" }, LOCAL, at());
    await phone.pullAll();
    const e = await latest();

    const r = await act(phone, e.id, "undo", JSON.stringify({ clientTime: "2026-11-30T06:24:00" }));
    const body = (await r.json()) as { entry: ActivityItem; rev: number };
    expect(r.status).toBe(200);
    expect(body.entry).toMatchObject({ undoOf: e.id, deviceId: phone.deviceId, deviceName: "Pixel 9" });
    const pulled = await phone.pullOnce();
    const got = (pulled.body.changes as Change[]).filter((c) => c.syncId === txId(2));
    expect(got).toHaveLength(1);
    expect(got[0]!.data).toMatchObject({ category: "Groceries" });
    expect(pulled.body.nextSince).toBe(body.rev);

    const again = await act(phone, e.id, "undo");
    expect(again.status).toBe(409);
    expect(await again.json()).toMatchObject({ error: "undo_refused" });
    expect((await act(phone, e.id, "redo")).status).toBe(200);
    expect((await act(phone, 999999, "undo")).status).toBe(404);
    expect((await act(phone, "abc", "undo")).status).toBe(404);
    expect((await act(phone, e.id, "undo", "not json")).status).toBe(400);
  });
});
