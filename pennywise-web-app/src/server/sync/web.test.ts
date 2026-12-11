import { createHash, randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { and, eq } from "drizzle-orm";
import { beforeEach, describe, expect, it } from "vitest";
import type { SignedIn } from "../auth";
import type { Db } from "../db";
import * as s from "../db/schema";
import { replaceSnapshot } from "../import/store";
import { transactionDetail, transactionList } from "../queries/transactions";
import { addUser, goldenBackup, testDb } from "../testing";
import { type Change, FakePhone } from "./fake-phone";
import { webIdOf, webIdPrefix } from "./projection";
import { importBackup } from "./seed";
import { seedSyncId } from "./tables";
import {
  EditError, addCategory, addPlain, addTransaction, conflictCount, conflictList, dismissConflict, editCategory, editTransaction,
  findRow, javaLocalDateTime, localNow, manualHash, renamedRule, restoreTransaction, settlePerson, trashList, trashTransaction, useConflict,
} from "./web";
import {
  handleAddCategory, handleAddTransaction, handleDismissConflict, handleEditCategory, handleEditTransaction, handleRestoreTransaction,
  handleSettlePerson, handleTrashTransaction, handleUseConflict,
} from "./web-api";
import { personKey } from "@/core/people";

const A = "user-a", B = "user-b";
const T0 = 1_796_000_000_000; // 2026-11-30T00:53:20Z
const at = (ms = 0) => new Date(T0 + ms);
const LOCAL = "2026-11-30T06:23:20.000"; // the browser's local time then (UTC+5:30)
const golden = () => JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as { database: Record<string, Record<string, unknown>[]> };
const goldenRow = (tbl: string, id: number) => golden().database[tbl]!.find((r) => r.id === id)!;
const as = (id: string): SignedIn => ({ id, name: id, email: `${id}@example.test`, role: "member" });

async function syncRow(db: Db, userId: string, tbl: string, syncId: string) {
  return (await db.select().from(s.syncRows).where(and(eq(s.syncRows.userId, userId), eq(s.syncRows.tbl, tbl), eq(s.syncRows.syncId, syncId))))[0];
}
const txRow = (db: Db, userId: string, id: number) => syncRow(db, userId, "transactions", seedSyncId("transactions", String(id)));
const listed = async (db: Db, userId: string) => (await transactionList(db, userId, { period: "all" }))!;
const err = async (p: Promise<unknown>) => { try { await p; } catch (e) { return e as EditError; } throw new Error("no error"); };

let db: Db;
beforeEach(async () => {
  db = await testDb();
  await addUser(db, A);
  await addUser(db, B);
  await importBackup(db, A, golden(), at(-1000));
});

describe("transaction edits", () => {
  it("change category, note and the exclude flag as the phone's DAO does, and the pages follow at once", async () => {
    const before = (await txRow(db, A, 2))!;
    expect((await listed(db, A)).rows.find((r) => r.id === 2)!.category).toBe("Groceries");

    await editTransaction(db, A, 2, { category: "Food" }, LOCAL, at());
    const row = (await txRow(db, A, 2))!;
    // updateCategoryById: only the category and updatedAt change.
    expect(row.data).toEqual({ ...goldenRow("transactions", 2), category: "Food", updatedAt: LOCAL });
    expect(row).toMatchObject({ deleted: false, deviceId: null, changedAt: T0 });
    expect(row.rev).toBeGreaterThan(before.rev);
    expect((await listed(db, A)).rows.find((r) => r.id === 2)!.category).toBe("Food");

    await editTransaction(db, A, 2, { description: "  Weekly shop  ", excludedFromAnalytics: true }, LOCAL, at(1));
    expect((await txRow(db, A, 2))!.data).toMatchObject({ description: "Weekly shop", excludedFromAnalytics: true, category: "Food" });
    expect((await transactionDetail(db, A, 2))!.tx).toMatchObject({ description: "Weekly shop", excludedFromAnalytics: true });
    // An excluded row stays listed but isn't counted: the INR expenses drop by its amount, the USD ones don't move.
    const totals = (await listed(db, A)).totals.byCurrency;
    await editTransaction(db, A, 2, { excludedFromAnalytics: false }, LOCAL, at(2));
    const again = (await listed(db, A)).totals.byCurrency;
    expect(again.get("INR")!.expenses.minus(totals.get("INR")!.expenses).toFixed()).toBe("1200.5");
    expect(again.get("USD")!.expenses.toFixed()).toBe(totals.get("USD")!.expenses.toFixed());

    // Clearing the note writes null; the same values again write nothing.
    await editTransaction(db, A, 2, { description: "" }, LOCAL, at(3));
    const cleared = (await txRow(db, A, 2))!;
    expect(cleared.data!.description).toBeNull();
    expect(await editTransaction(db, A, 2, { description: null, category: "Food" }, LOCAL, at(4))).toEqual({ changed: false });
    expect((await txRow(db, A, 2))!.rev).toBe(cleared.rev);
  });

  it("refuses an unknown category, an overlong note, a missing row, and rows from an import made before sync", async () => {
    expect((await err(editTransaction(db, A, 2, { category: "Nope" }, LOCAL))).message).toMatch(/categories/);
    expect((await err(editTransaction(db, A, 2, { description: "x".repeat(2001) }, LOCAL))).status).toBe(400);
    expect((await err(editTransaction(db, A, 2, { excludedFromAnalytics: "yes" }, LOCAL))).status).toBe(400);
    expect((await err(editTransaction(db, A, 999, { category: "Food" }, LOCAL))).status).toBe(404);
    // The pages' tables only (no sync rows): the site can't write the whole row, so it says why.
    await replaceSnapshot(db, B, goldenBackup());
    const e = await err(editTransaction(db, B, 2, { category: "Food" }, LOCAL));
    expect(e.status).toBe(409);
    expect(e.message).toMatch(/import the backup again/i);
  });

  it("reaches a paired phone on its next pull, without a device, and doesn't come back to the site", async () => {
    const phone = await FakePhone.paired(db, A);
    await phone.pullAll();
    await editTransaction(db, A, 3, { category: "Others" }, LOCAL, at());
    const r = await phone.pullOnce();
    const changes = r.body.changes as (Change & { deviceId: string | null })[];
    expect(changes).toHaveLength(1);
    expect(changes[0]).toMatchObject({ tbl: "transactions", op: "upsert", deviceId: null, changedAt: T0, data: { id: 3, category: "Others" } });
  });

  it("an edit wins over a row a phone wrote with a clock ahead (it moves past it)", async () => {
    const phone = await FakePhone.paired(db, A);
    const id = seedSyncId("transactions", "3");
    await phone.push([{ tbl: "transactions", syncId: id, op: "upsert", changedAt: T0 + 5000, data: { ...goldenRow("transactions", 3), category: "Food" } }], {}, undefined, at(5000));
    await editTransaction(db, A, 3, { category: "Others" }, LOCAL, at());
    expect((await syncRow(db, A, "transactions", id))!).toMatchObject({ changedAt: T0 + 5001, deviceId: null, data: { category: "Others" } });
    expect(await conflictCount(db, A, at())).toBe(0);
  });

  it("trash and restore: the phone's soft delete, kept in the tombstone, and back again", async () => {
    await trashTransaction(db, A, 2, LOCAL, at());
    const trashed = (await txRow(db, A, 2))!;
    // softDeleteTransaction: deleted, hash prefixed with the id, updatedAt now.
    expect(trashed).toMatchObject({ deleted: true, deviceId: null, changedAt: T0 });
    expect(trashed.data).toEqual({ ...goldenRow("transactions", 2), isDeleted: true, transactionHash: "DELETED_2_golden-2", updatedAt: LOCAL });
    expect((await listed(db, A)).rows.map((r) => r.id)).not.toContain(2);
    expect(await transactionDetail(db, A, 2)).toBeNull();
    // Trash lists it, and the golden backup's own trashed row (14), newest first.
    expect((await trashList(db, A)).map((t) => t.id)).toEqual([2, 14]);

    const phone = await FakePhone.paired(db, A);
    await phone.pullAll();
    expect(phone.rows.get(`transactions/${trashed.syncId}`)).toBeNull();

    await restoreTransaction(db, A, 2, LOCAL, at(1));
    // undoDeleteTransaction: not deleted, the prefixed hash kept.
    expect((await txRow(db, A, 2))!.data).toEqual({ ...goldenRow("transactions", 2), isDeleted: false, transactionHash: "DELETED_2_golden-2", updatedAt: LOCAL });
    expect((await listed(db, A)).rows.map((r) => r.id)).toContain(2);
    await phone.pullAll();
    expect(phone.rows.get(`transactions/${trashed.syncId}`)).toMatchObject({ id: 2, isDeleted: false });

    // A row the backup brought in already trashed comes back the same way.
    await restoreTransaction(db, A, 14, LOCAL, at(2));
    expect((await txRow(db, A, 14))!.data).toMatchObject({ isDeleted: false, transactionHash: "golden-14" });
    expect((await trashList(db, A))).toEqual([]);
    // Neither can be restored twice, nor a live row trashed after it's gone.
    expect((await err(restoreTransaction(db, A, 2, LOCAL))).status).toBe(404);
  });

  it("a phone's own trash shows in the site's Trash, and can be restored there", async () => {
    const phone = await FakePhone.paired(db, A);
    const id = seedSyncId("transactions", "5");
    await phone.push([{ tbl: "transactions", syncId: id, op: "delete", changedAt: T0 }], {}, undefined, at());
    expect((await trashList(db, A)).map((t) => [t.id, t.data.transactionHash])).toContainEqual([5, "DELETED_5_golden-5"]);
    await restoreTransaction(db, A, 5, LOCAL, at(1));
    await phone.pullAll();
    expect(phone.rows.get(`transactions/${id}`)).toMatchObject({ id: 5, isDeleted: false, transactionHash: "DELETED_5_golden-5" });
  });
});

describe("adding a transaction", () => {
  const input = (extra: Record<string, unknown> = {}) => ({
    amount: "012.50", currency: "INR", type: "EXPENSE", merchant: " Corner Cafe ", category: "Food",
    dateTime: "2026-11-30T09:00", account: "Alpha Bank_1111", note: "Lunch", ...extra,
  });

  it("writes the phone's manual entry with no id, and shows it on every page under its own id", async () => {
    const before = await listed(db, A);
    const { id } = await addTransaction(db, A, input(), LOCAL, at());
    expect(id).toBeLessThan(0);
    const held = (await findRow(db, A, "transactions", id))!;
    expect(webIdOf(held.syncId)).toBe(id);
    expect(webIdPrefix(id)).toBe(held.syncId.slice(0, 13));
    // AddTransactionUseCase: MD5 of "MANUAL_<amount>_<merchant>_<LocalDateTime.toString()>".
    const hash = createHash("md5").update("MANUAL_12.50_Corner Cafe_2026-11-30T09:00").digest("hex");
    expect(held.data).toEqual({
      amount: "12.50", merchantName: "Corner Cafe", category: "Food", transactionType: "EXPENSE", dateTime: "2026-11-30T09:00:00",
      description: "Lunch", smsBody: null, bankName: "Alpha Bank", smsSender: null, accountNumber: "1111", balanceAfter: null,
      transactionHash: hash, isRecurring: false, isDeleted: false, excludedFromAnalytics: false, createdAt: LOCAL, updatedAt: LOCAL,
      currency: "INR", fromAccount: null, toAccount: null, fromBankName: null, toBankName: null, reference: null, loanId: null,
      loanContribution: null, lentSharesTotal: null, receiptPath: null, budgetCategory: null, budgetImpactType: null, groupId: null,
      profileId: null, transferPairId: null, rewardTierId: null, rewardChannel: null, rewardExcluded: null, reimbursementStatus: null,
      reimbursedById: null, refundedTotal: null, refundLinkedTotal: null,
    });
    expect(held.data.id).toBeUndefined();
    // Listed, with its detail page, and counted.
    const after = await listed(db, A);
    expect(after.count).toBe(before.count + 1);
    expect(after.rows.find((r) => r.id === id)).toMatchObject({ merchant: "Corner Cafe", amount: "12.5", currency: "INR" });
    expect((await transactionDetail(db, A, id))!.tx).toMatchObject({ merchantName: "Corner Cafe", description: "Lunch" });
    expect(after.totals.byCurrency.get("INR")!.expenses.minus(before.totals.byCurrency.get("INR")!.expenses).toFixed()).toBe("12.5");
    // It can be edited before a phone numbers it.
    await editTransaction(db, A, id, { category: "Shopping" }, LOCAL, at(1));
    expect((await transactionDetail(db, A, id))!.tx.category).toBe("Shopping");
  });

  it("merges with the id the phone gives it, without a copy", async () => {
    const phone = await FakePhone.paired(db, A);
    await phone.pullAll();
    const { id } = await addTransaction(db, A, input(), LOCAL, at());
    const count = (await listed(db, A)).count;
    await phone.pullAll();
    const [key, row] = [...phone.rows].find(([, r]) => r?.merchantName === "Corner Cafe")!;
    const syncId = key.split("/")[1]!;
    expect(row!.id).toBeUndefined();
    // The phone numbers it and pushes it back, after the site's version.
    expect((await phone.push([{ tbl: "transactions", syncId, op: "upsert", changedAt: T0 + 10, data: { ...row, id: 900 } }], {}, undefined, at(10))).status).toBe(200);
    const list = await listed(db, A);
    expect(list.count).toBe(count);
    expect(list.rows.map((r) => r.id)).toContain(900);
    expect(list.rows.map((r) => r.id)).not.toContain(id);
    const typed = await db.select({ id: s.transactions.sourceId }).from(s.transactions).where(and(eq(s.transactions.userId, A), eq(s.transactions.merchantName, "Corner Cafe")));
    expect(typed).toEqual([{ id: 900 }]);
    // The old page id is gone; the phone's works.
    expect(await transactionDetail(db, A, id)).toBeNull();
    expect((await err(editTransaction(db, A, id, { category: "Food" }, LOCAL))).status).toBe(404);
    await editTransaction(db, A, 900, { category: "Shopping" }, LOCAL, at(20));
    expect((await syncRow(db, A, "transactions", syncId))!.data).toMatchObject({ id: 900, category: "Shopping" });
  });

  it("checks what it's given", async () => {
    const cases: [Record<string, unknown>, RegExp][] = [
      [{ amount: "0" }, /amount/], [{ amount: "-5" }, /amount/], [{ amount: "1e3" }, /amount/], [{ type: "TRANSFER" }, /type/],
      [{ currency: "XYZ" }, /currencies/], [{ category: "Nope" }, /categories/], [{ dateTime: "yesterday" }, /date/],
      [{ account: "Nowhere_0000" }, /accounts/], [{ currency: "USD" }, /holds INR/], [{ note: "x".repeat(2001) }, /note/],
    ];
    for (const [extra, message] of cases) expect((await err(addTransaction(db, A, input(extra), LOCAL, at()))).message, JSON.stringify(extra)).toMatch(message);
    // No account means the phone's "Manual Entry"; the merchant falls back to the category.
    const { id } = await addTransaction(db, A, input({ account: "", merchant: "", currency: "USD" }), LOCAL, at());
    expect((await findRow(db, A, "transactions", id))!.data).toMatchObject({ bankName: "Manual Entry", accountNumber: null, merchantName: "Food", currency: "USD" });
    // The same amount, merchant and time twice is refused, as the phone's unique hash does.
    await addTransaction(db, A, input(), LOCAL, at());
    expect((await err(addTransaction(db, A, input(), LOCAL, at()))).status).toBe(409);
  });

  it("formats times as java.time does, and takes the browser's time only when it's believable", () => {
    expect(javaLocalDateTime("2026-11-30T09:00:00")).toBe("2026-11-30T09:00");
    expect(javaLocalDateTime("2026-11-30T09:00:05")).toBe("2026-11-30T09:00:05");
    expect(javaLocalDateTime("2026-11-30T09:00:05.120")).toBe("2026-11-30T09:00:05.120");
    expect(javaLocalDateTime("2026-11-30T09:00:00.0001")).toBe("2026-11-30T09:00:00.000100");
    expect(manualHash("1", "A", "2026-11-30T09:00:00")).toBe(createHash("md5").update("MANUAL_1_A_2026-11-30T09:00").digest("hex"));
    expect(localNow("2026-11-30T09:03:20.123", at())).toBe("2026-11-30T09:03:20.123");
    expect(localNow("2026-12-30T09:03:20", at())).toBe("2026-11-30T00:53:20.000");
    expect(localNow("garbage", at())).toBe("2026-11-30T00:53:20.000");
  });
});

describe("categories", () => {
  it("adds one as createCategory does, with no id until the phone gives it one", async () => {
    const { id } = await addCategory(db, A, { name: " Pets ", color: "#43a047", isIncome: false }, LOCAL, at());
    const row = (await findRow(db, A, "categories", id))!;
    expect(row.data).toEqual({
      name: "Pets", color: "#43A047", icon: null, parentId: null, isSystem: false, systemName: null, isIncome: false,
      isHidden: false, displayOrder: 999, createdAt: LOCAL, updatedAt: LOCAL,
    });
    const typed = await db.select().from(s.categories).where(and(eq(s.categories.userId, A), eq(s.categories.name, "Pets")));
    expect(typed).toHaveLength(1);
    expect(typed[0]!.sourceId).toBe(id);
    // Usable at once for a transaction; a second "Pets" is refused (the phone's names are unique).
    await editTransaction(db, A, 2, { category: "Pets" }, LOCAL, at(1));
    expect((await err(addCategory(db, A, { name: "Pets", color: "#43A047", isIncome: false }, LOCAL))).status).toBe(409);
    expect((await err(addCategory(db, A, { name: "", color: "#43A047", isIncome: false }, LOCAL))).status).toBe(400);
    expect((await err(addCategory(db, A, { name: "X", color: "red", isIncome: false }, LOCAL))).status).toBe(400);
  });

  it("a rename moves every row that names it, each its own change, as renameReferences does", async () => {
    const phone = await FakePhone.paired(db, A);
    const id = () => randomUUID();
    const ids = { budgetOld: id(), budgetNew: id(), budgetOther: id(), budgetTyped: id(), snap: id(), snapTyped: id(), map: id(), rec: id(), sub: id(), rule: id(), ruleOther: id() };
    const rows: [string, string, Record<string, unknown>][] = [
      ["budget_categories", ids.budgetOld, { id: 1, budgetId: 1, categoryName: "Groceries", budgetAmount: "100.00", matchType: null }],
      ["budget_categories", ids.budgetNew, { id: 2, budgetId: 1, categoryName: "Market", budgetAmount: "50.5", matchType: null }],
      ["budget_categories", ids.budgetOther, { id: 3, budgetId: 2, categoryName: "Groceries", budgetAmount: "70", matchType: null }],
      ["budget_categories", ids.budgetTyped, { id: 4, budgetId: 3, categoryName: "Groceries", budgetAmount: "5", matchType: "TYPE" }],
      ["budget_category_month_snapshots", ids.snap, { id: 1, budgetId: 1, year: 2026, month: 10, categoryName: "Groceries", budgetAmount: "100", matchType: null }],
      ["budget_category_month_snapshots", ids.snapTyped, { id: 2, budgetId: 1, year: 2026, month: 10, categoryName: "Groceries", budgetAmount: "1", matchType: "TYPE" }],
      ["merchant_mappings", ids.map, { merchantName: "FreshMart", category: "Groceries", createdAt: "2026-11-01T00:00:00", updatedAt: "2026-11-01T00:00:00" }],
      ["recurring_transactions", ids.rec, { id: 1, category: "Groceries", amount: "10" }],
      ["subscriptions", ids.sub, { id: 1, merchantName: "Box", category: "Groceries", amount: "10" }],
      ["rules", ids.rule, { id: "r1", name: "Veg", conditions: JSON.stringify([{ field: "CATEGORY", operator: "EQUALS", value: "groceries", logicalOperator: "AND" }]),
        actions: JSON.stringify([{ field: "CATEGORY", actionType: "SET", value: "Groceries" }, { field: "MERCHANT", actionType: "SET", value: "Groceries" }]) }],
      ["rules", ids.ruleOther, { id: "r2", name: "Other", conditions: "[]", actions: JSON.stringify([{ field: "CATEGORY", actionType: "SET", value: "Food" }]) }],
    ];
    await phone.push(rows.map(([tbl, syncId, data]) => ({ tbl, syncId, op: "upsert", changedAt: T0 - 500, data })), {}, undefined, at(-500));
    // A refund's budget category, and a trashed transaction, name it too.
    const refund = (await txRow(db, A, 4))!;
    expect(refund.data!.budgetCategory).toBe("Groceries");
    await phone.push([{ tbl: "transactions", syncId: seedSyncId("transactions", "36"), op: "upsert", changedAt: T0 - 400, data: { ...goldenRow("transactions", 36), category: "Groceries" } }], {}, undefined, at(-400));
    await phone.push([{ tbl: "transactions", syncId: seedSyncId("transactions", "36"), op: "delete", changedAt: T0 - 300 }], {}, undefined, at(-300));
    const trashedBefore = (await txRow(db, A, 36))!;
    await phone.pullAll();

    const result = await editCategory(db, A, 2, { name: "Market", color: "#E53935", isIncome: false }, LOCAL, at());
    const category = (await syncRow(db, A, "categories", seedSyncId("categories", "2")))!;
    expect(category.data).toEqual({ ...goldenRow("categories", 2), name: "Market", color: "#E53935", updatedAt: LOCAL });

    // Transactions (category and budget category, with updatedAt), splits.
    const groceries = golden().database.transactions!.filter((t) => t.category === "Groceries" && !t.isDeleted).map((t) => t.id as number);
    for (const n of groceries) expect((await txRow(db, A, n))!.data, `transaction ${n}`).toMatchObject({ category: "Market", updatedAt: LOCAL });
    expect((await txRow(db, A, 4))!.data).toMatchObject({ category: "Refund", budgetCategory: "Market", updatedAt: LOCAL });
    expect((await syncRow(db, A, "transaction_splits", seedSyncId("transaction_splits", "1")))!.data).toMatchObject({ category: "Market" });
    // The budget that had both: one allocation, the amounts added at BigDecimal's scale; the other budget renamed; typed ones untouched.
    expect((await syncRow(db, A, "budget_categories", ids.budgetOld))!).toMatchObject({ deleted: true });
    expect((await syncRow(db, A, "budget_categories", ids.budgetNew))!.data).toMatchObject({ categoryName: "Market", budgetAmount: "150.50" });
    expect((await syncRow(db, A, "budget_categories", ids.budgetOther))!.data).toMatchObject({ categoryName: "Market" });
    expect((await syncRow(db, A, "budget_categories", ids.budgetTyped))!.data).toMatchObject({ categoryName: "Groceries" });
    expect((await syncRow(db, A, "budget_category_month_snapshots", ids.snap))!.data).toMatchObject({ categoryName: "Market" });
    expect((await syncRow(db, A, "budget_category_month_snapshots", ids.snapTyped))!.data).toMatchObject({ categoryName: "Groceries" });
    expect((await syncRow(db, A, "merchant_mappings", ids.map))!.data).toMatchObject({ category: "Market", updatedAt: "2026-11-01T00:00:00" });
    expect((await syncRow(db, A, "recurring_transactions", ids.rec))!.data).toMatchObject({ category: "Market" });
    expect((await syncRow(db, A, "subscriptions", ids.sub))!.data).toMatchObject({ category: "Market" });
    const rule = (await syncRow(db, A, "rules", ids.rule))!.data!;
    expect(JSON.parse(rule.conditions as string)).toEqual([{ field: "CATEGORY", operator: "EQUALS", value: "Market", logicalOperator: "AND" }]);
    expect(JSON.parse(rule.actions as string)).toEqual([{ field: "CATEGORY", actionType: "SET", value: "Market" }, { field: "MERCHANT", actionType: "SET", value: "Groceries" }]);
    const untouched = (await syncRow(db, A, "rules", ids.ruleOther))!;
    expect(untouched.deviceId).toBe(phone.deviceId);
    // The trashed transaction's tombstone is renamed where it is, with no new rev.
    const trashedAfter = (await txRow(db, A, 36))!;
    expect(trashedAfter.data).toMatchObject({ category: "Market", isDeleted: true });
    expect(trashedAfter.rev).toBe(trashedBefore.rev);

    // Category + transactions + 4 refund/others + split + 3 budget + snapshot + mapping + recurring + subscription + rule.
    const pulled = (await phone.pullOnce()).body.changes as (Change & { deviceId: string | null })[];
    expect(pulled.length).toBe(1 + result.moved);
    expect(pulled.every((c) => c.deviceId === null)).toBe(true);
    expect(pulled.filter((c) => c.tbl === "transactions").length).toBe(groceries.length + 1);
    expect(pulled.filter((c) => c.tbl === "budget_categories").map((c) => c.op).sort()).toEqual(["delete", "upsert", "upsert"]);
    // The pages show the new name.
    expect((await listed(db, A)).rows.filter((r) => r.category === "Groceries")).toEqual([]);
    expect((await listed(db, A)).rows.filter((r) => r.category === "Market").length).toBe(groceries.length);
  });

  it("keeps a built-in's kind and pins its identity, and refuses a name in use", async () => {
    const phone = await FakePhone.paired(db, A);
    const id = randomUUID();
    await phone.push([{ tbl: "categories", syncId: id, op: "upsert", changedAt: T0 - 1, data: { id: 40, name: "Bills", color: "#888888", isSystem: true, systemName: null, isIncome: false } }], {}, undefined, at(-1));
    await editCategory(db, A, 40, { name: "Utilities", color: "#1E88E5", isIncome: true }, LOCAL, at());
    expect((await syncRow(db, A, "categories", id))!.data).toMatchObject({ name: "Utilities", isIncome: false, systemName: "Bills", isSystem: true });
    expect((await err(editCategory(db, A, 40, { name: "Food", color: "#1E88E5", isIncome: false }, LOCAL))).status).toBe(409);
    // Colour only: no references move.
    expect(await editCategory(db, A, 1, { name: "Food", color: "#5E35B1", isIncome: false }, LOCAL, at(1))).toEqual({ changed: true, moved: 0 });
  });

  it("renames rules as withCategoryRenamed does", () => {
    const rule = { id: "r", conditions: JSON.stringify([{ field: "CATEGORY", operator: "EQUALS", value: "FOOD" }]), actions: "[]" };
    expect(JSON.parse(renamedRule(rule, "Food", "Meals")!.conditions as string)[0].value).toBe("Meals");
    expect(renamedRule({ id: "r", conditions: "not json", actions: "[]" }, "Food", "Meals")).toBeNull();
    expect(renamedRule({ id: "r", conditions: "[]", actions: JSON.stringify([{ field: "CATEGORY", actionType: "SET", value: "food" }]) }, "Food", "Meals")).toBeNull();
    expect(addPlain("100.00", "50.5")).toBe("150.50");
    expect(addPlain("1", "2")).toBe("3");
  });
});

describe("settle up", () => {
  const loanRow = (db: Db, userId: string, id: number) => syncRow(db, userId, "loans", seedSyncId("loans", String(id)));
  const keyOf = (id: number) => {
    const l = goldenRow("loans", id);
    return personKey(typeof l.personId === "number" ? l.personId : null, l.personName as string);
  };

  it("settles every open loan with the person as the phone's settleLoans does, and the pages and the phone follow", async () => {
    const phone = await FakePhone.paired(db, A, "Pixel test");
    await phone.pullAll(1000, true);
    const open = golden().database.loans!.filter((l) => personKey(typeof l.personId === "number" ? l.personId : null, l.personName as string) === keyOf(1) && l.status !== "SETTLED");
    expect(open.length).toBeGreaterThan(0);
    expect(await settlePerson(db, A, keyOf(1), LOCAL, at())).toEqual({ settled: open.length });
    for (const l of open) {
      const row = (await loanRow(db, A, l.id as number))!;
      // LoanDao.settleLoans: only status, the remainder, settledAt and updatedAt change.
      expect(row.data).toEqual({ ...l, status: "SETTLED", remainingAmount: "0", settledAt: LOCAL, updatedAt: LOCAL });
      expect(row).toMatchObject({ deleted: false, deviceId: null, changedAt: T0 });
    }
    // The pages' loans follow at once (net worth, forgiven loans).
    const pages = await db.select().from(s.loans).where(and(eq(s.loans.userId, A), eq(s.loans.sourceId, 1)));
    expect(pages[0]).toMatchObject({ status: "SETTLED", remainingAmount: "0" });
    // Nothing else was written: no repayment, no balance row, no loan event.
    const pulled = (await phone.pullOnce()).body.changes as Change[];
    expect(pulled.map((c) => c.tbl)).toEqual(open.map(() => "loans"));
    // Again: nothing is open any more.
    expect((await err(settlePerson(db, A, keyOf(1), LOCAL, at(1)))).status).toBe(409);
  });

  it("refuses someone unknown and another user's people", async () => {
    expect((await err(settlePerson(db, A, "~Nobody Example", LOCAL, at()))).status).toBe(404);
    expect((await err(settlePerson(db, A, 42, LOCAL, at()))).status).toBe(404);
    expect((await err(settlePerson(db, B, keyOf(1), LOCAL, at()))).status).toBe(404);
  });

  it("answers through its route, signed in and with the site's header", async () => {
    const req = (body: unknown, headers: Record<string, string> = { "x-pennywise": "1" }) =>
      new Request("http://localhost/api/edits/people/settle", { method: "POST", body: JSON.stringify(body), headers });
    expect((await handleSettlePerson(req({ key: keyOf(1) }), db, null, at())).status).toBe(401);
    expect((await handleSettlePerson(req({ key: keyOf(1) }, {}), db, as(A), at())).status).toBe(403);
    const ok = await handleSettlePerson(req({ key: keyOf(1), localNow: LOCAL }), db, as(A), at());
    expect(ok.status).toBe(200);
    expect(((await loanRow(db, A, 1))!.data as { status: string }).status).toBe("SETTLED");
  });
});

describe("conflicts", () => {
  async function makeConflict() {
    const phone = await FakePhone.paired(db, A, "Pixel test");
    const syncId = seedSyncId("transactions", "3");
    await editTransaction(db, A, 3, { category: "Others" }, LOCAL, at());
    // The phone's older change arrives after the site's: it loses and is logged.
    const stale = { ...goldenRow("transactions", 3), category: "Food" };
    const r = await phone.push([{ tbl: "transactions", syncId, op: "upsert", changedAt: T0 - 60_000, data: stale }], {}, undefined, at(1000));
    expect((r.body.results as { status: string }[])[0]!.status).toBe("stale");
    return { phone, syncId, stale };
  }

  it("lists the losing versions of 30 days with the device and the winner, and uses one as a new change", async () => {
    const { phone, syncId, stale } = await makeConflict();
    const list = await conflictList(db, A, at(2000));
    expect(list).toHaveLength(1);
    expect(list[0]).toMatchObject({ tbl: "transactions", syncId, device: "Pixel test", deleted: false, data: stale, current: { deviceId: null, data: { category: "Others" } } });
    expect(await conflictCount(db, A, at(2000))).toBe(1);
    expect(await conflictCount(db, A, at(31 * 24 * 3600_000))).toBe(0);

    await useConflict(db, A, list[0]!.id, at(3000));
    expect((await syncRow(db, A, "transactions", syncId))!).toMatchObject({ deviceId: null, changedAt: T0 + 3000, data: stale });
    expect((await listed(db, A)).rows.find((r) => r.id === 3)!.category).toBe("Food");
    expect(await conflictList(db, A, at(3000))).toEqual([]);
    const pulled = (await phone.pullOnce()).body.changes as Change[];
    expect(pulled.at(-1)).toMatchObject({ syncId, data: { category: "Food" } });
  });

  it("dismisses one without changing data, and only the owner can act on it", async () => {
    const { syncId } = await makeConflict();
    const [c] = await conflictList(db, A, at(2000));
    expect((await err(useConflict(db, B, c!.id, at()))).status).toBe(404);
    expect((await err(dismissConflict(db, B, c!.id))).status).toBe(404);
    const before = (await syncRow(db, A, "transactions", syncId))!;
    await dismissConflict(db, A, c!.id);
    expect(await conflictList(db, A, at(2000))).toEqual([]);
    expect((await syncRow(db, A, "transactions", syncId))!).toEqual(before);
  });
});

describe("isolation and routes", () => {
  it("an edit only ever touches the signed-in user's rows", async () => {
    await importBackup(db, B, golden(), at(-1000));
    const bBefore = await db.select().from(s.syncRows).where(eq(s.syncRows.userId, B));
    await editTransaction(db, A, 2, { category: "Food" }, LOCAL, at());
    await trashTransaction(db, A, 3, LOCAL, at());
    await addTransaction(db, A, { amount: "1", currency: "INR", type: "EXPENSE", merchant: "M", category: "Food", dateTime: "2026-11-30T09:00", account: null, note: null }, LOCAL, at());
    await editCategory(db, A, 2, { name: "Market", color: "#E53935", isIncome: false }, LOCAL, at());
    expect(await db.select().from(s.syncRows).where(eq(s.syncRows.userId, B))).toEqual(bBefore);
    expect((await listed(db, B)).rows.find((r) => r.id === 2)!.category).toBe("Groceries");
    // A's site-made row isn't B's to edit.
    const { id } = await addCategory(db, A, { name: "Pets", color: "#43A047", isIncome: false }, LOCAL, at());
    expect((await err(editCategory(db, B, id, { name: "Mine", color: "#43A047", isIncome: false }, LOCAL))).status).toBe(404);
  });

  it("every edit route wants a session and the site's header", async () => {
    const calls: [string, (req: Request, user: SignedIn | null) => Promise<Response>][] = [
      ["add transaction", (r, u) => handleAddTransaction(r, db, u)],
      ["edit transaction", (r, u) => handleEditTransaction(r, db, u, "2")],
      ["trash", (r, u) => handleTrashTransaction(r, db, u, "2")],
      ["restore", (r, u) => handleRestoreTransaction(r, db, u, "2")],
      ["add category", (r, u) => handleAddCategory(r, db, u)],
      ["edit category", (r, u) => handleEditCategory(r, db, u, "2")],
      ["use conflict", (r, u) => handleUseConflict(r, db, u, "1")],
      ["dismiss conflict", (r, u) => handleDismissConflict(r, db, u, "1")],
    ];
    const before = await db.select().from(s.syncRows).where(eq(s.syncRows.userId, A));
    for (const [name, call] of calls) {
      const req = (headers: Record<string, string>) => new Request("http://localhost/api/edits/x", { method: "POST", body: "{}", headers });
      expect((await call(req({ "x-pennywise": "1" }), null)).status, name).toBe(401);
      expect((await call(req({}), as(A))).status, name).toBe(403);
    }
    expect(await db.select().from(s.syncRows).where(eq(s.syncRows.userId, A))).toEqual(before);
  });

  it("answers edits through the routes", async () => {
    const req = (method: string, body: unknown) => new Request("http://localhost/api/edits/x", { method, body: typeof body === "string" ? body : JSON.stringify(body), headers: { "x-pennywise": "1" } });
    const ok = await handleEditTransaction(req("PATCH", { category: "Food", localNow: LOCAL }), db, as(A), "2", at());
    expect(ok.status).toBe(200);
    expect((await txRow(db, A, 2))!.data).toMatchObject({ category: "Food", updatedAt: LOCAL });
    expect((await handleEditTransaction(req("PATCH", "not json"), db, as(A), "2", at())).status).toBe(400);
    expect((await handleEditTransaction(req("PATCH", { category: "Food" }), db, as(A), "abc", at())).status).toBe(404);
    const bad = await handleEditTransaction(req("PATCH", { category: "Nope" }), db, as(A), "2", at());
    expect(bad.status).toBe(400);
    expect(((await bad.json()) as { error: string }).error).toMatch(/categories/);
    const added = await handleAddTransaction(req("POST", { amount: "5", currency: "INR", type: "INCOME", category: "Salary", dateTime: "2026-11-30T08:00", localNow: LOCAL }), db, as(A), at());
    const { id } = (await added.json()) as { id: number };
    expect(id).toBeLessThan(0);
    expect((await handleTrashTransaction(req("POST", { localNow: LOCAL }), db, as(A), String(id), at(1))).status).toBe(200);
    expect((await handleRestoreTransaction(req("POST", { localNow: LOCAL }), db, as(A), String(id), at(2))).status).toBe(200);
    expect((await handleAddCategory(req("POST", { name: "Gifts", color: "#D81B60", isIncome: true }), db, as(A), at())).status).toBe(200);
    expect((await handleDismissConflict(new Request("http://localhost/x", { method: "DELETE", headers: { "x-pennywise": "1" } }), db, as(A), "77")).status).toBe(404);
  });

  it("edits made with no phone paired wait in sync for the next pairing", async () => {
    await editTransaction(db, A, 2, { category: "Food" }, LOCAL, at());
    await trashTransaction(db, A, 3, LOCAL, at());
    const phone = await FakePhone.paired(db, A);
    await phone.pullAll(1000, true);
    expect(phone.rows.get(`transactions/${seedSyncId("transactions", "2")}`)).toMatchObject({ id: 2, category: "Food" });
    expect(phone.rows.get(`transactions/${seedSyncId("transactions", "3")}`)).toBeNull();
  });
});
