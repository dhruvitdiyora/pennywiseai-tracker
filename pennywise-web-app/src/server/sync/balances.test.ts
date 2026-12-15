import { readFileSync } from "node:fs";
import { and, asc, eq, gt } from "drizzle-orm";
import { beforeEach, describe, expect, it } from "vitest";
import type { Db } from "../db";
import * as s from "../db/schema";
import { accountsView } from "../queries/accounts";
import { addUser, testDb } from "../testing";
import { isoLocal, nanosOf } from "./balances";
import { FakePhone } from "./fake-phone";
import { importBackup } from "./seed";
import { EditError, addTransaction, restoreTransaction, trashTransaction } from "./web";

/**
 * Balance rows written with a transaction added, trashed or restored on the site, against what
 * the phone's AccountBalanceRepository writes for the same action on the golden backup's
 * accounts (made-up data). Each expected figure is worked out by hand from the phone's rules.
 */

const A = "user-a", B = "user-b";
const T0 = 1_796_000_000_000;
const at = (ms = 0) => new Date(T0 + ms);
const LOCAL = "2026-11-30T06:23:20.000";
const NOW = "2026-11-30T06:23:20"; // LOCAL as the phone's backup writes a time
type Root = { database: Record<string, Record<string, unknown>[]> };
const golden = () => JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as Root;
const goldenBalance = (id: number) => golden().database.account_balances!.find((r) => r.id === id)!;
const without = <T extends Record<string, unknown>>(row: T, key: string) => Object.fromEntries(Object.entries(row).filter(([k]) => k !== key));

const err = async (p: Promise<unknown>) => { try { await p; } catch (e) { return e as EditError; } throw new Error("no error"); };

/** The balance rows written after rev [since], oldest first. */
async function written(db: Db, userId: string, since: number) {
  const r = s.syncRows;
  return db.select().from(r).where(and(eq(r.userId, userId), eq(r.tbl, "account_balances"), gt(r.rev, since))).orderBy(asc(r.rev), asc(r.syncId));
}
async function topRev(db: Db, userId: string) {
  const rows = await db.select({ rev: s.syncRows.rev }).from(s.syncRows).where(eq(s.syncRows.userId, userId));
  return Math.max(0, ...rows.map((x) => x.rev));
}
/** The account's balance as the Accounts page shows it. */
async function shown(db: Db, userId: string, bank: string, last4: string) {
  const v = (await accountsView(db, userId))!;
  const all = [...v.sections.flatMap((x) => x.accounts), ...v.notCounted, ...v.archived, ...v.ignored];
  return all.find((a) => a.bankName === bank && a.last4 === last4)?.balance;
}

const input = (extra: Record<string, unknown> = {}) => ({
  amount: "500", currency: "INR", type: "EXPENSE", merchant: "Example Shop", category: "Food", dateTime: "2026-11-29T10:15", account: "", note: "", ...extra,
});

let db: Db;
beforeEach(async () => {
  db = await testDb();
  await addUser(db, A);
  await addUser(db, B);
  await importBackup(db, A, golden(), at(-1000));
  await importBackup(db, B, golden(), at(-1000));
});

describe("times", () => {
  it("print as ISO_LOCAL_DATE_TIME and step by the nanosecond", () => {
    expect(isoLocal(nanosOf("2026-11-30T06:23:20.000")!)).toBe("2026-11-30T06:23:20");
    expect(isoLocal(nanosOf("2026-11-30T06:23")!)).toBe("2026-11-30T06:23:00");
    expect(isoLocal(nanosOf("2026-09-05T10:00:00")! - 1n)).toBe("2026-09-05T09:59:59.999999999");
    expect(isoLocal(nanosOf("2026-11-30T06:23:20.12")!)).toBe("2026-11-30T06:23:20.12");
    expect(nanosOf("not a time")).toBeNull();
  });
});

describe("an SMS-tracked bank account (Alpha ••1111, latest 70000.25)", () => {
  it("trash gives an expense back with a TRANSACTION row off the latest; restore takes it again; twice does nothing more", async () => {
    const r0 = await topRev(db, A);
    await trashTransaction(db, A, 2, LOCAL, at()); // EXPENSE 1200.50
    const [trash, ...more] = await written(db, A, r0);
    expect(more).toHaveLength(0);
    // applyDeleteBalanceShift → shiftSingleAccount: latest.copy(id = 0, balance + 1200.50, now, transactionId = null).
    expect(trash!.data).toEqual({
      ...without(goldenBalance(5), "id"), balance: "71200.75", timestamp: NOW, transactionId: null, sourceType: "TRANSACTION", smsSource: null,
    });
    expect(trash).toMatchObject({ deviceId: null, deleted: false });
    expect(await shown(db, A, "Alpha Bank", "1111")).toBe("71200.75");

    // A second click finds nothing to trash, and moves nothing.
    const r1 = await topRev(db, A);
    expect((await err(trashTransaction(db, A, 2, LOCAL, at(1)))).status).toBe(404);
    expect(await written(db, A, r1)).toHaveLength(0);

    // Restore: the same row's effect again, with its id; stamped after the newest row (same browser time).
    await restoreTransaction(db, A, 2, LOCAL, at(2));
    const [back, ...rest] = await written(db, A, r1);
    expect(rest).toHaveLength(0);
    expect(back!.data).toMatchObject({ balance: "70000.25", timestamp: "2026-11-30T06:23:20.001", transactionId: 2, sourceType: "TRANSACTION" });
    expect(await shown(db, A, "Alpha Bank", "1111")).toBe("70000.25");

    const r2 = await topRev(db, A);
    expect((await err(restoreTransaction(db, A, 2, LOCAL, at(3)))).status).toBe(404);
    expect(await written(db, A, r2)).toHaveLength(0);
    expect(await shown(db, A, "Alpha Bank", "1111")).toBe("70000.25");
  });

  it("an add with the account picked moves it (income up, expense down); with no account nothing moves", async () => {
    const r0 = await topRev(db, A);
    await addTransaction(db, A, input({ type: "INCOME", amount: "250.5", category: "Salary", account: "Alpha Bank_1111" }), LOCAL, at());
    const [row, ...more] = await written(db, A, r0);
    expect(more).toHaveLength(0);
    // applyTransactionToBalance; the new transaction has no phone id yet, so no transactionId.
    expect(row!.data).toEqual({
      ...without(goldenBalance(5), "id"), balance: "70250.75", timestamp: NOW, transactionId: null, sourceType: "TRANSACTION", smsSource: null,
    });
    expect(await shown(db, A, "Alpha Bank", "1111")).toBe("70250.75");

    const r1 = await topRev(db, A);
    await addTransaction(db, A, input({ amount: "0050.00" }), LOCAL, at(1));
    expect(await written(db, A, r1)).toHaveLength(0);
    // A double click: the same hash is refused, and nothing moves.
    await addTransaction(db, A, input({ amount: "100", account: "Alpha Bank_1111" }), LOCAL, at(2));
    const r2 = await topRev(db, A);
    expect((await err(addTransaction(db, A, input({ amount: "100", account: "Alpha Bank_1111" }), LOCAL, at(3)))).status).toBe(409);
    expect(await written(db, A, r2)).toHaveLength(0);
    expect(await shown(db, A, "Alpha Bank", "1111")).toBe("70150.75");
  });

  it("a transfer: each leg as the phone moves it", async () => {
    // A paired leg moves only its own account: 7 is the source (EXPENSE) on ••1111, 8 the destination (INCOME) on ••8888.
    await trashTransaction(db, A, 7, LOCAL, at());
    expect(await shown(db, A, "Alpha Bank", "1111")).toBe("80010.25");
    await trashTransaction(db, A, 8, LOCAL, at(1));
    expect(await shown(db, A, "Zeta Bank", "8888")).toBe("-6000");
    // A standalone transfer (44: ••1111 → ••0000, no banks named): the source leg is found by its
    // last 4 and gets its money back; the other side has no account, so nothing else moves.
    const r = await topRev(db, A);
    await trashTransaction(db, A, 44, LOCAL, at(2));
    const rows = await written(db, A, r);
    expect(rows.map((x) => [x.data!.accountLast4, x.data!.balance])).toEqual([["1111", "82010.25"]]);
  });
});

describe("a credit card and a loan (owed: spending raises them)", () => {
  it("card: trashing a CREDIT lowers what's owed, adding an expense raises it", async () => {
    await trashTransaction(db, A, 6, LOCAL, at()); // CREDIT 2500 on the card ••2222 (owed 12000.50)
    expect(await shown(db, A, "Alpha Bank", "2222")).toBe("9500.50");
    await addTransaction(db, A, input({ amount: "99.5", account: "Alpha Bank_2222" }), LOCAL, at(1));
    expect(await shown(db, A, "Alpha Bank", "2222")).toBe("9600.00");
    const r = await topRev(db, A);
    await restoreTransaction(db, A, 6, LOCAL, at(2));
    const [row] = await written(db, A, r);
    expect(row!.data).toMatchObject({ balance: "12100.00", isCreditCard: true, creditLimit: "50000", transactionId: 6 });
  });

  it("loan: an expense on it raises the amount owed", async () => {
    await addTransaction(db, A, input({ amount: "1000", account: "Gamma Bank_4444" }), LOCAL, at());
    expect(await shown(db, A, "Gamma Bank", "4444")).toBe("201000");
  });
});

describe("a manual account (Beta ••3333, USD, latest MANUAL row 1500.75, no OPENING yet)", () => {
  it("trash pins the opening from before, then re-derives the MANUAL row; restore re-derives it back", async () => {
    const r0 = await topRev(db, A);
    await trashTransaction(db, A, 3, LOCAL, at()); // EXPENSE 45.99 USD
    const rows = await written(db, A, r0);
    expect(rows).toHaveLength(2);
    const opening = rows.find((x) => x.data!.sourceType === "OPENING")!;
    const manual = rows.find((x) => x.data!.sourceType === "MANUAL")!;
    // ensureManualOpening: 1500.75 − (−45.99 − 25 − 40 + 60) = 1551.74, just before the first row (row 8).
    expect(opening.data).toEqual({
      ...without(goldenBalance(9), "id"), balance: "1551.74", timestamp: "2026-09-05T09:59:59.999999999", transactionId: null,
      sourceType: "OPENING", smsSource: null,
    });
    // writeManualCurrentRow updates the newest MANUAL row (9): 1551.74 + (−25 − 40 + 60).
    expect(manual.data).toEqual({ ...goldenBalance(9), balance: "1546.74", timestamp: NOW });
    expect(await shown(db, A, "Beta Bank", "3333")).toBe("1546.74");

    // Restore: the opening stays; only the MANUAL row changes.
    const r1 = await topRev(db, A);
    await restoreTransaction(db, A, 3, LOCAL, at(1));
    const back = await written(db, A, r1);
    expect(back.map((x) => [x.syncId, x.data!.balance, x.data!.timestamp])).toEqual([[manual.syncId, "1500.75", "2026-11-30T06:23:20.001"]]);
    expect(await shown(db, A, "Beta Bank", "3333")).toBe("1500.75");
  });

  it("a JPY manual account counts only its JPY rows, and an add on it re-derives it", async () => {
    await addTransaction(db, A, input({ amount: "1000", currency: "JPY", account: "Yen Bank_1234" }), LOCAL, at());
    // Opening = 150000 − (−1500 − 1001) = 152501; current = 152501 − 1500 − 1001 − 1000.
    expect(await shown(db, A, "Yen Bank", "1234")).toBe("149000");
  });
});

describe("a linked debit card's spend (18: 1500 on Epsilon card ••7700, linked to ••7777 at 8000)", () => {
  it("moves the linked account it was booked on, as the phone does (#1785), and only then", async () => {
    // Golden as is: the spend never reached ••7777's rows, so neither side moves.
    const r0 = await topRev(db, A);
    await trashTransaction(db, A, 18, LOCAL, at());
    expect(await written(db, A, r0)).toHaveLength(0);

    // The phone booked it on ••7777 (that row carries its id): trash gives it back, restore takes it again.
    const C = "user-c";
    await addUser(db, C);
    const root = golden();
    root.database.account_balances!.find((r) => r.id === 14)!.transactionId = 18;
    await importBackup(db, C, root, at(-1000));
    await trashTransaction(db, C, 18, LOCAL, at());
    expect(await shown(db, C, "Epsilon Bank", "7777")).toBe("9500");
    await restoreTransaction(db, C, 18, LOCAL, at(1));
    expect(await shown(db, C, "Epsilon Bank", "7777")).toBe("8000");
  });
});

describe("what doesn't move", () => {
  it("an account with no balance row, a transaction with no account, and other currencies and users", async () => {
    const r0 = await topRev(db, A);
    await trashTransaction(db, A, 18, LOCAL, at()); // Epsilon ••7700: no balance row
    await trashTransaction(db, A, 25, LOCAL, at(1)); // no account
    expect(await written(db, A, r0)).toHaveLength(0);

    // The USD trash on Beta touches Beta's rows only; the other user's rows don't move at all.
    const rB = await topRev(db, B);
    const r1 = await topRev(db, A);
    await trashTransaction(db, A, 3, LOCAL, at(2));
    expect(new Set((await written(db, A, r1)).map((x) => x.data!.bankName))).toEqual(new Set(["Beta Bank"]));
    expect(await shown(db, A, "Alpha Bank", "1111")).toBe("70000.25");
    expect(await written(db, B, rB)).toHaveLength(0);
    expect(await shown(db, B, "Beta Bank", "3333")).toBe("1500.75");
  });

  it("a transaction in another currency than its SMS-tracked account's leaves the account alone", async () => {
    const root = golden();
    const t45 = root.database.transactions!.find((t) => t.id === 45)!;
    t45.currency = "USD"; // on Alpha ••1111, an INR account
    await importBackup(db, A, root, at(-500));
    const r = await topRev(db, A);
    await trashTransaction(db, A, 45, LOCAL, at());
    expect(await written(db, A, r)).toHaveLength(0);
    expect(await shown(db, A, "Alpha Bank", "1111")).toBe("70000.25");
  });
});

describe("with a phone paired", () => {
  it("the balance row reaches the phone in the same pull, and comes back once with the phone's id, never doubled", async () => {
    const phone = await FakePhone.paired(db, A);
    await phone.pullAll();
    await trashTransaction(db, A, 2, LOCAL, at());
    const r = await phone.pullOnce();
    const changes = (r.body as { changes: { tbl: string; op: string; syncId: string; deviceId: string | null; data: Record<string, unknown> }[] }).changes;
    expect(changes.map((c) => [c.tbl, c.op, c.deviceId])).toEqual([["transactions", "delete", null], ["account_balances", "upsert", null]]);
    const row = changes[1]!;
    expect(row.data.id).toBeUndefined();

    // The phone numbers it (as SyncEngine does for a row with no id) and pushes it back under the same sync id.
    const pushed = await phone.push([{ tbl: "account_balances", syncId: row.syncId, op: "upsert", changedAt: T0 + 60_000, data: { ...row.data, id: 20 } }], {}, undefined, at(60_000));
    expect(pushed.status).toBe(200);
    const pages = await db.select({ sourceId: s.accountBalances.sourceId, balance: s.accountBalances.balance }).from(s.accountBalances)
      .where(and(eq(s.accountBalances.userId, A), eq(s.accountBalances.bankName, "Alpha Bank"), eq(s.accountBalances.accountLast4, "1111")));
    expect(pages.map((p) => p.sourceId).sort((x, y) => x - y)).toEqual([1, 2, 3, 4, 5, 20]);
    expect(await shown(db, A, "Alpha Bank", "1111")).toBe("71200.75");
  });
});
