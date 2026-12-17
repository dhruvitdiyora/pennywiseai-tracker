import { readFileSync } from "node:fs";
import { and, eq } from "drizzle-orm";
import { beforeEach, describe, expect, it } from "vitest";
import { settleText } from "@/components/settle-text";
import { formatMoney } from "@/components/money";
import { MASK } from "@/core/format";
import type { SignedIn } from "../auth";
import type { Db } from "../db";
import * as s from "../db/schema";
import { addUser, testDb } from "../testing";
import { activityList } from "./activity";
import { type Change, FakePhone } from "./fake-phone";
import { importBackup } from "./seed";
import { seedSyncId } from "./tables";
import { undoActivity } from "./undo";
import { type EditError, settleLoan } from "./web";
import { handleSettleLoan } from "./web-api";

/*
 * Settle one loan from the website (brief 4, part B): the rows the phone's
 * LoanRepository.settleLoan writes, for that loan only, with clear refusals. Made-up data only
 * (the golden backup).
 */
const A = "user-a", B = "user-b";
const T0 = 1_796_000_000_000;
const at = (ms = 0) => new Date(T0 + ms);
const LOCAL = "2026-11-30T06:23:20.000";
const SEEN = "2026-11-20T08:00:00"; // every golden loan's updatedAt
type Golden = { database: Record<string, Record<string, unknown>[]> };
const golden = () => JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as Golden;
const goldenRow = (tbl: string, id: number) => golden().database[tbl]!.find((r) => r.id === id)!;
const loanId = (id: number) => seedSyncId("loans", String(id));
const as = (id: string): SignedIn => ({ id, name: id, email: `${id}@example.test`, role: "member" });
const err = async (p: Promise<unknown>) => { try { await p; } catch (e) { return e as EditError; } throw new Error("no error"); };

let db: Db;
async function loanNow(userId: string, id: number) {
  const [r] = await db.select().from(s.syncRows).where(and(eq(s.syncRows.userId, userId), eq(s.syncRows.tbl, "loans"), eq(s.syncRows.syncId, loanId(id))));
  return r ?? null;
}

beforeEach(async () => {
  db = await testDb();
  await addUser(db, A);
  await addUser(db, B);
  await importBackup(db, A, golden(), at(-1000));
});

describe("settle one loan", () => {
  it("writes what LoanRepository.settleLoan writes, for that loan only, and the phone gets only that", async () => {
    const phone = await FakePhone.paired(db, A, "Pixel test");
    await phone.pullAll(1000, true);
    expect(await settleLoan(db, A, 1, SEEN, LOCAL, at())).toEqual({ settled: 1 });
    const row = (await loanNow(A, 1))!;
    expect(row.data).toEqual({ ...goldenRow("loans", 1), status: "SETTLED", remainingAmount: "0", settledAt: LOCAL, updatedAt: LOCAL });
    expect(row).toMatchObject({ deleted: false, deviceId: null, changedAt: T0 });
    // The person's other loans (2 in INR, 6 in USD) stay open: only the one named is settled.
    for (const other of [2, 6]) expect((await loanNow(A, other))!.data).toMatchObject({ status: "ACTIVE", remainingAmount: goldenRow("loans", other).remainingAmount });
    const page = await db.select().from(s.loans).where(and(eq(s.loans.userId, A), eq(s.loans.sourceId, 1)));
    expect(page[0]).toMatchObject({ status: "SETTLED", remainingAmount: "0" });
    // Nothing else: no repayment, no balance row.
    const pulled = (await phone.pullOnce()).body.changes as Change[];
    expect(pulled.map((c) => [c.tbl, c.syncId])).toEqual([["loans", loanId(1)]]);
  });

  it("a borrowed loan is settled the same way: nothing is left to pay", async () => {
    await settleLoan(db, A, 5, SEEN, LOCAL, at());
    expect((await loanNow(A, 5))!.data).toMatchObject({ direction: "BORROWED", status: "SETTLED", remainingAmount: "0", settledAt: LOCAL });
  });

  it("refuses a loan already settled, one changed since the page loaded, and another user's", async () => {
    const settled = await err(settleLoan(db, A, 4, SEEN, LOCAL, at()));
    expect([settled.status, settled.message]).toEqual([409, "This loan is already settled. Reload the page."]);
    const changed = await err(settleLoan(db, A, 1, "2026-11-25T10:00:00", LOCAL, at()));
    expect(changed.status).toBe(409);
    expect(changed.message).toMatch(/changed since/);
    expect((await loanNow(A, 1))!.data).toMatchObject({ status: "ACTIVE" }); // untouched
    // Settled once, a second try (a page still open elsewhere) is refused.
    await settleLoan(db, A, 1, SEEN, LOCAL, at());
    expect((await err(settleLoan(db, A, 1, SEEN, LOCAL, at(1)))).status).toBe(409);
    // User B has none of A's rows: A's loan isn't there for B, and B's try writes nothing.
    expect((await err(settleLoan(db, B, 2, SEEN, LOCAL, at()))).status).toBeGreaterThanOrEqual(404);
    expect(await loanNow(B, 2)).toBeNull();
    expect((await loanNow(A, 2))!.data).toMatchObject({ status: "ACTIVE" });
    expect((await err(settleLoan(db, A, 999, SEEN, LOCAL, at()))).status).toBe(404);
    expect((await err(settleLoan(db, A, 2, { bad: 1 }, LOCAL, at()))).status).toBe(400);
  });

  it("answers through its route, signed in and with the site's header", async () => {
    const req = (body: unknown, headers: Record<string, string> = { "x-pennywise": "1" }) =>
      new Request("http://localhost/api/edits/loans/1/settle", { method: "POST", body: JSON.stringify(body), headers });
    expect((await handleSettleLoan(req({ seen: SEEN }), db, null, "1", at())).status).toBe(401);
    expect((await handleSettleLoan(req({ seen: SEEN }, {}), db, as(A), "1", at())).status).toBe(403);
    expect((await handleSettleLoan(req({ seen: SEEN }), db, as(A), "x1", at())).status).toBe(404);
    expect((await handleSettleLoan(req({ seen: SEEN, localNow: LOCAL }), db, as(A), "1", at())).status).toBe(200);
    expect((await loanNow(A, 1))!.data).toMatchObject({ status: "SETTLED" });
    const again = await handleSettleLoan(req({ seen: SEEN, localNow: LOCAL }), db, as(A), "1", at(1));
    expect(again.status).toBe(409);
  });

  it("shows in Activity as a settle, and Undo opens it again with what was left", async () => {
    await settleLoan(db, A, 2, SEEN, LOCAL, at()); // LENT 400: one share of a bill, nothing repaid
    const [e] = (await activityList(db, A)).entries.filter((x) => x.tbl === "loans" && x.syncId === loanId(2));
    expect(e).toMatchObject({ undo: "available", info: { fields: { status: ["ACTIVE", "SETTLED"], remainingAmount: ["400", "0"] } } });
    await undoActivity(db, A, e!.id, LOCAL, at(10));
    expect((await loanNow(A, 2))!.data).toMatchObject({ status: "ACTIVE", remainingAmount: "400", settledAt: null });
  });
});

describe("the confirm's words", () => {
  const loan = { id: 7, direction: "LENT" as const, originalAmount: "1240", remainingAmount: "300", currency: "EUR" };
  const bill = (sourceId: number, merchantName: string) => ({ sourceId, merchantName, dateTime: "2026-12-03T20:00:00", currency: "EUR" });
  const onLoans = [
    { bill: bill(10, "Example Cafe"), amount: "30", loan: { id: 7 } },
    { bill: bill(11, "Sample Store"), amount: "45", loan: { id: 7 } },
    { bill: bill(12, "Other Shop"), amount: "9", loan: { id: 8 } },
  ];

  it("names the loan or the bill, what is still open, and the other bills on the same loan", () => {
    const own = settleText(false, "Alex Example", loan, onLoans);
    // Each amount in its own currency, formatted as the phone formats it.
    const eur = (a: string) => formatMoney(false, a, "EUR");
    expect(eur("1240")).toMatch(/€/);
    expect(own.what).toBe(`You lent ${eur("1240")}`);
    expect(own.left).toBe(eur("300"));
    expect(own.others).toEqual(["Example Cafe (3 Dec 2026)", "Sample Store (3 Dec 2026)"]);
    const share = settleText(false, "Alex Example", loan, onLoans, { item: onLoans[0]!, owed: true });
    expect(share.what).toBe(`Alex Example's share of Example Cafe, ${eur("30")}`);
    expect(share.others).toEqual(["Sample Store (3 Dec 2026)"]); // the bill it sits on isn't "another"
    const paid = settleText(false, "Alex Example", { ...loan, direction: "BORROWED" }, onLoans, { item: onLoans[1]!, owed: false });
    expect(paid.what).toBe(`Your part of Sample Store, which Alex Example paid, ${eur("45")}`);
  });

  it("masks every amount while amounts are hidden", () => {
    const t = settleText(true, "Alex Example", loan, onLoans, { item: onLoans[0]!, owed: true });
    expect(t.left).toBe(MASK);
    expect(t.what).toBe(`Alex Example's share of Example Cafe, ${MASK}`);
    expect(settleText(true, "Alex Example", loan, onLoans).what).toBe(`You lent ${MASK}`);
    expect(JSON.stringify(t)).not.toMatch(/€|30|1.240/);
  });
});
