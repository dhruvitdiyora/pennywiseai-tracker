import { readFileSync } from "node:fs";
import { beforeEach, describe, expect, it } from "vitest";
import type { Db } from "../db";
import { transactionDetail, transactionList } from "../queries/transactions";
import { addUser, testDb } from "../testing";
import { type Change, FakePhone } from "./fake-phone";
import { importBackup } from "./seed";
import { seedSyncId } from "./tables";

/* "Reimbursable" / "Reimbursed" from the phone's reimbursementStatus (brief 4, part B). Made-up data only. */
const A = "user-a";
const T0 = 1_796_000_000_000;
const at = (ms = 0) => new Date(T0 + ms);
type Golden = { database: Record<string, Record<string, unknown>[]> };
const golden = () => JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as Golden;
const goldenRow = (tbl: string, id: number) => golden().database[tbl]!.find((r) => r.id === id)!;

let db: Db;
beforeEach(async () => {
  db = await testDb();
  await addUser(db, A);
  await importBackup(db, A, golden(), at(-1000));
});

describe("reimbursement label", () => {
  it("lists and shows a row's reimbursement as the phone stores it; unknown values show nothing", async () => {
    const g = golden();
    const tx = g.database.transactions!;
    tx.find((t) => t.id === 1)!.reimbursementStatus = "PENDING";
    tx.find((t) => t.id === 2)!.reimbursementStatus = "REIMBURSED";
    tx.find((t) => t.id === 3)!.reimbursementStatus = "SOMETHING_NEW";
    const C = "user-c";
    await addUser(db, C);
    await importBackup(db, C, g, at(-1000));
    const rows = (await transactionList(db, C, { period: "all" }))!.rows;
    const of = (id: number) => rows.find((r) => r.id === id)?.reimbursement;
    expect([of(1), of(2), of(3), of(4)]).toEqual(["PENDING", "REIMBURSED", null, null]);
    expect((await transactionDetail(db, C, 1))!.tx.reimbursementStatus).toBe("PENDING");
    // Another user's rows don't carry it.
    expect((await transactionDetail(db, A, 1))!.tx.reimbursementStatus).toBeNull();
  });

  it("follows the phone: a pushed change sets it, and clearing it clears the label", async () => {
    const phone = await FakePhone.paired(db, A, "Pixel test");
    await phone.pullAll(1000, true);
    const row = (status: string | null): Change => ({
      tbl: "transactions", syncId: seedSyncId("transactions", "1"), op: "upsert", changedAt: T0,
      data: { ...goldenRow("transactions", 1), reimbursementStatus: status },
    });
    await phone.push([row("PENDING")], { seenRev: phone.since }, undefined, at());
    expect((await transactionDetail(db, A, 1))!.tx.reimbursementStatus).toBe("PENDING");
    await phone.push([{ ...row(null), changedAt: T0 + 5 }], { seenRev: phone.since }, undefined, at(5));
    expect((await transactionDetail(db, A, 1))!.tx.reimbursementStatus).toBeNull();
  });
});
