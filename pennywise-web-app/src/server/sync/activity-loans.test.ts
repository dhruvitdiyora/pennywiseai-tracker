import { readFileSync } from "node:fs";
import { personKey } from "@/core/people";
import { and, eq } from "drizzle-orm";
import { beforeEach, describe, expect, it } from "vitest";
import type { Db } from "../db";
import * as s from "../db/schema";
import { addUser, testDb } from "../testing";
import { type ActivityItem, activityList } from "./activity";
import { type Change, FakePhone } from "./fake-phone";
import { importBackup } from "./seed";
import { seedSyncId } from "./tables";
import { redoActivity, undoActivity } from "./undo";
import { type EditError, settlePerson } from "./web";

/**
 * Undo of a loan change (brief 2, item 1): only a settle can be undone, as the phone's
 * `LoanRepository.reopenLoan` does it, with what is left worked out from the rows as they are now
 * (`remainingFor`), never copied from the log. A settle that a repayment made, and a repayment's
 * own change of what is left, are view only. Made-up data only.
 */

const A = "user-a";
const T0 = 1_796_000_000_000;
const at = (ms = 0) => new Date(T0 + ms);
const LOCAL = "2026-11-30T06:23:20.000";
/** Past the wait after a settle a phone pushed (SETTLE_WAIT_MS). */
const LATER = 3 * 60_000;
type Root = { database: Record<string, Record<string, unknown>[]> };
const golden = () => JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as Root;
const goldenRow = (tbl: string, id: number) => golden().database[tbl]!.find((r) => r.id === id)!;
const loanId = (id: number) => seedSyncId("loans", String(id));
const err = async (p: Promise<unknown>) => { try { await p; } catch (e) { return e as EditError; } throw new Error("no error"); };
const list = async () => (await activityList(db, A)).entries;
const loanEntries = async (id: number) => (await list()).filter((e) => e.tbl === "loans" && e.syncId === loanId(id));

async function loanNow(id: number) {
  const [r] = await db.select().from(s.syncRows).where(and(eq(s.syncRows.userId, A), eq(s.syncRows.tbl, "loans"), eq(s.syncRows.syncId, loanId(id))));
  return r!.data!;
}

/** LoanDao.settleLoans on a golden loan, as the phone pushes it. */
const settled = (id: number, changedAt: number): Change => ({
  tbl: "loans", syncId: loanId(id), op: "upsert", changedAt,
  data: { ...goldenRow("loans", id), status: "SETTLED", remainingAmount: "0", settledAt: "2026-11-30T09:00:00", updatedAt: "2026-11-30T09:00:00" },
});
/** A repayment the phone recorded on loan [loan] (recordManualRepayment: a new transaction linked to it). */
const repayment = (n: number, loan: number, amount: string, type: string, changedAt: number): Change => ({
  tbl: "transactions", syncId: `55555555-5555-4555-8555-${String(n).padStart(12, "0")}`, op: "upsert", changedAt,
  data: { ...goldenRow("transactions", 10), id: 2000 + n, amount, transactionType: type, loanId: loan, loanContribution: null, transactionHash: `loan_repayment_${n}`, merchantName: "Person A", description: "Loan repayment" },
});

let db: Db;
let phone: FakePhone;
beforeEach(async () => {
  db = await testDb();
  await addUser(db, A);
  await importBackup(db, A, golden(), at(-1000));
  phone = await FakePhone.paired(db, A, "Pixel 9");
  await phone.pullAll();
});

const push = (changes: Change[], ms: number) => phone.push(changes, { seenRev: phone.since }, undefined, at(ms));

describe("undo of a settle", () => {
  it("settled on the site: Undo opens it with what is left worked out from the rows, as reopenLoan does; Redo settles it again", async () => {
    const loan = goldenRow("loans", 1); // LENT 1,000: 1,000 out, 400 back
    await settlePerson(db, A, personKey(loan.personId as number, String(loan.personName)), LOCAL, at());
    const [e] = await loanEntries(1);
    expect(e).toMatchObject({ undo: "available", info: { fields: { status: ["ACTIVE", "SETTLED"], remainingAmount: ["600", "0"] } } });

    // A repayment linked after the settle counts: what is left is worked out now, not copied from the log.
    await push([repayment(1, 1, "100", "INCOME", T0 + 10)], 10);
    await undoActivity(db, A, e!.id, LOCAL, at(20));
    expect(await loanNow(1)).toMatchObject({ status: "ACTIVE", remainingAmount: "500", settledAt: null });

    await redoActivity(db, A, e!.id, LOCAL, at(30));
    expect(await loanNow(1)).toMatchObject({ status: "SETTLED", remainingAmount: "0", settledAt: LOCAL });
  });

  it("settled on the phone: Undo opens it again", async () => {
    await push([settled(1, T0)], 0);
    const [e] = await loanEntries(1);
    expect(e!.undo).toBe("available");
    await undoActivity(db, A, e!.id, LOCAL, at(LATER));
    expect(await loanNow(1)).toMatchObject({ status: "ACTIVE", remainingAmount: "600", settledAt: null, updatedAt: LOCAL });
  });

  it("a share of a split bill: what is left is its principal (the share), nothing repaid", async () => {
    await push([settled(2, T0)], 0); // loan 2: one 400 share of bill 11, no linked rows
    const [e] = await loanEntries(2);
    await undoActivity(db, A, e!.id, LOCAL, at(LATER));
    expect(await loanNow(2)).toMatchObject({ status: "ACTIVE", remainingAmount: "400" });
  });

  it("a borrowed loan: money out repays it", async () => {
    await push([settled(5, T0)], 0); // BORROWED 3,000: 3,000 in
    await push([repayment(2, 5, "1000", "EXPENSE", T0 + 5)], 5);
    const [e] = await loanEntries(5);
    await undoActivity(db, A, e!.id, LOCAL, at(LATER));
    expect(await loanNow(5)).toMatchObject({ status: "ACTIVE", remainingAmount: "2000" });
  });

  it("a loan that turned around since: worked out the way it runs now", async () => {
    await push([settled(1, T0)], 0);
    const [e] = await loanEntries(1);
    // The phone turned it (flipDirection) and settled it again: BORROWED 300, the 400 back is now principal.
    await push([{ ...settled(1, T0 + 5), data: { ...settled(1, T0 + 5).data, direction: "BORROWED", originalAmount: "1400" } }], 5);
    // Undo still finds it settled; the 1,000 out now repays it: 1,400 − 1,000 = 400.
    await undoActivity(db, A, e!.id, LOCAL, at(LATER));
    expect(await loanNow(1)).toMatchObject({ status: "ACTIVE", remainingAmount: "400", direction: "BORROWED" });
  });

  it("refuses when it is open again already, or what is left can't be worked out", async () => {
    await push([settled(1, T0)], 0);
    const [e] = await loanEntries(1);
    await push([{ ...settled(1, T0 + 5), data: { ...goldenRow("loans", 1), updatedAt: "2026-11-30T09:05:00" } }], 5);
    expect((await err(undoActivity(db, A, e!.id, LOCAL, at(LATER)))).message).toMatch(/open again/);

    // A stored loan the site can't read (pushes are checked, so this stands for rows from before
    // that check): it can't tell what is left, so it refuses.
    await push([settled(3, T0 + 20)], 20);
    const data = await loanNow(3);
    await db.update(s.syncRows).set({ data: { ...data, direction: "SHARED" } }).where(and(eq(s.syncRows.userId, A), eq(s.syncRows.tbl, "loans"), eq(s.syncRows.syncId, loanId(3))));
    const [e3] = await loanEntries(3);
    expect(e3).toMatchObject({ undo: "none", reason: expect.stringMatching(/can't work out/i) });
    const r = await err(undoActivity(db, A, e3!.id, LOCAL, at(LATER)));
    expect(r.status).toBe(409);
    expect(r.message).toMatch(/can't work out what is still owed/i);
  });
});

describe("a settle a repayment made, and a repayment's own change, are view only", () => {
  const paidOff = (ms: number): Change => ({ ...settled(1, T0 + ms), data: { ...settled(1, T0 + ms).data } });
  const noUndo = async (e: ActivityItem | undefined) => {
    expect(e).toBeDefined();
    expect(e!.undo).toBe("none");
    expect(e!.reason).toMatch(/repayment/);
    expect((await err(undoActivity(db, A, e!.id, LOCAL, at(LATER)))).status).toBe(409);
    expect(await loanNow(1)).toMatchObject({ status: "SETTLED" });
  };

  it("repayment in the same batch; the repayment itself is view only too", async () => {
    await push([paidOff(0), repayment(3, 1, "600", "INCOME", T0)], 0);
    await noUndo((await loanEntries(1))[0]);
    const added = (await list()).find((e) => e.tbl === "transactions" && e.action === "added")!;
    expect(added).toMatchObject({ undo: "none", info: { onLoan: true } });
    expect(added.reason).toMatch(/on a loan/);
  });

  it("repayment in an earlier batch", async () => {
    await push([repayment(3, 1, "600", "INCOME", T0)], 0);
    await push([paidOff(1)], 1);
    await noUndo((await loanEntries(1))[0]);
  });

  it("repayment in a later batch (the phone sends loans before transactions)", async () => {
    await push([paidOff(0)], 0);
    await push([repayment(3, 1, "600", "INCOME", T0 + 1)], 1);
    await noUndo((await loanEntries(1))[0]);
  });

  it("a repayment that paid it off, linked after a settle up", async () => {
    const loan = goldenRow("loans", 1);
    await settlePerson(db, A, personKey(loan.personId as number, String(loan.personName)), LOCAL, at());
    await push([repayment(3, 1, "600", "INCOME", T0 + 1)], 1);
    await noUndo((await loanEntries(1))[0]);
  });

  it("a change of only what is left (a repayment): Remove the repayment on your phone", async () => {
    await push([{ ...settled(1, T0), data: { ...goldenRow("loans", 1), remainingAmount: "500" } }, repayment(4, 1, "100", "INCOME", T0)], 0);
    const [e] = await loanEntries(1);
    expect(e).toMatchObject({ undo: "none", info: { fields: { remainingAmount: ["600", "500"] } } });
    expect(e!.reason).toMatch(/Remove the repayment on your phone/);
  });

  it("a reopen made on the phone isn't undone here", async () => {
    await push([settled(4, T0)], 0); // already settled in the fixture: nothing new
    await push([{ tbl: "loans", syncId: loanId(4), op: "upsert", changedAt: T0 + 1, data: { ...goldenRow("loans", 4), status: "ACTIVE", settledAt: null, remainingAmount: "1500" } }], 1);
    const [e] = await loanEntries(4);
    expect(e!.undo).toBe("none");
  });
});

describe("a settle a phone pushed moments ago (its repayment may still be on its way)", () => {
  const listAt = async (ms: number) => (await activityList(db, A, {}, at(ms))).entries.filter((e) => e.tbl === "loans" && e.syncId === loanId(1));

  it("from a phone: no Undo for the first 2 minutes, in the list and at Undo; then Undo works", async () => {
    await push([settled(1, T0)], 0);
    const [e] = await listAt(60_000);
    expect(e).toMatchObject({ undo: "none", reason: "Still syncing: try again in a minute." });
    const r = await err(undoActivity(db, A, e!.id, LOCAL, at(60_000)));
    expect(r.status).toBe(409);
    expect(r.message).toBe("Still syncing: try again in a minute.");
    expect(await loanNow(1)).toMatchObject({ status: "SETTLED" });

    expect((await listAt(2 * 60_000))[0]!.undo).toBe("available");
    await undoActivity(db, A, e!.id, LOCAL, at(2 * 60_000));
    expect(await loanNow(1)).toMatchObject({ status: "ACTIVE", remainingAmount: "600" });
  });

  it("the repayment arriving within the wait: paid off, view only", async () => {
    await push([settled(1, T0)], 0);
    await push([repayment(5, 1, "600", "INCOME", T0 + 5_000)], 5_000);
    const [e] = await listAt(LATER);
    expect(e).toMatchObject({ undo: "none", reason: expect.stringMatching(/repayment/) });
  });

  it("settled on the site: Undo at once", async () => {
    const loan = goldenRow("loans", 1);
    await settlePerson(db, A, personKey(loan.personId as number, String(loan.personName)), LOCAL, at());
    const [e] = await listAt(1);
    expect(e!.undo).toBe("available");
    await undoActivity(db, A, e!.id, LOCAL, at(1));
    expect(await loanNow(1)).toMatchObject({ status: "ACTIVE" });
  });
});
