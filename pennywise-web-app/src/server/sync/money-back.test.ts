import { readFileSync } from "node:fs";
import { and, eq } from "drizzle-orm";
import { beforeEach, describe, expect, it } from "vitest";
import type { Db } from "../db";
import * as s from "../db/schema";
import { transactionDetail, transactionList } from "../queries/transactions";
import { addUser, testDb } from "../testing";
import { type Change, FakePhone } from "./fake-phone";
import { sumOrNull } from "./money-back";
import { importBackup } from "./seed";
import { seedSyncId } from "./tables";
import { conflictCount, conflictList, editTransaction, restoreTransaction, trashTransaction, useConflict } from "./web";

/**
 * Money back after a trash or restore on the site, against the phone's RefundLinkDao
 * (syncWithCounterparts, dropBrokenLinks). The golden backup (made-up data): purchase 46 (800)
 * was paid back by 47 (300 of 300) and 48 (60 of 100), 49 (1000) by 50 (400), 51 by 52 (USD 30).
 * [root] also lets 48 pay 40 of purchase 49, so one refund is spread over two purchases.
 */

const A = "user-a", B = "user-b";
const T0 = 1_796_000_000_000;
const at = (ms = 0) => new Date(T0 + ms);
const LOCAL = "2026-11-30T06:23:20.000";
type Row = Record<string, unknown>;
type Root = { database: Record<string, Row[]> };

function root(): Root {
  const r = JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as Root;
  r.database.refund_links!.push({ id: 5, purchaseId: 49, refundId: 48, amount: "40", createdAt: "2026-11-20T08:00:00" });
  const tx = txIn(r);
  tx(48).refundLinkedTotal = "100";
  tx(49).refundedTotal = "440";
  return r;
}
const txIn = (r: Root) => (id: number) => r.database.transactions!.find((t) => t.id === id)!;

let db: Db;
beforeEach(async () => {
  db = await testDb();
  await addUser(db, A);
  await addUser(db, B);
  await importBackup(db, A, root(), at(-1000));
  await importBackup(db, B, root(), at(-1000));
});

async function held(tbl: string, id: number, user = A) {
  const r = s.syncRows;
  return (await db.select().from(r).where(and(eq(r.userId, user), eq(r.tbl, tbl), eq(r.syncId, seedSyncId(tbl as never, String(id))))))[0]!;
}
const syncOf = async (tbl: string, key: string) =>
  (await db.select().from(s.syncRows).where(and(eq(s.syncRows.userId, A), eq(s.syncRows.syncId, seedSyncId(tbl as never, key)))))[0]!;
/** A row's two totals as stored for sync: [refundedTotal, refundLinkedTotal]. */
const totals = async (id: number) => { const d = (await held("transactions", id)).data!; return [d.refundedTotal, d.refundLinkedTotal]; };
/** The same two as the pages read them. */
const shown = async (id: number) => { const t = (await transactionDetail(db, A, id))!.tx; return [t.refundedTotal, t.refundLinkedTotal]; };
const trash = (id: number, ms = 0) => trashTransaction(db, A, id, LOCAL, at(ms));
const restore = (id: number, ms = 0) => restoreTransaction(db, A, id, LOCAL, at(ms));

describe("several refunds on one purchase", () => {
  it("trashing one leaves the others' sum, trashing all leaves none (null, not 0), restoring counts them again", async () => {
    const before = await held("transactions", 46);
    const income = async () => (await transactionList(db, A, { period: "all" }))!.totals.byCurrency.get("INR")!;
    const start = await income();

    await trash(47);
    expect(await totals(46)).toEqual(["60", null]);
    expect(await shown(46)).toEqual(["60", null]);
    const after = await held("transactions", 46);
    // The counterpart is a site edit like any other: only the total and updatedAt change.
    expect(after.data).toEqual({ ...before.data, refundedTotal: "60", updatedAt: LOCAL });
    expect(after).toMatchObject({ deviceId: null, deleted: false, changedAt: T0 });
    // The purchase counts 300 more; 47 itself counted nothing, so income stays.
    expect((await income()).expenses.minus(start.expenses).toFixed()).toBe("300");
    expect((await income()).income.toFixed()).toBe(start.income.toFixed());
    // The trashed row has no money back itself (syncRefundTotals on a deleted row).
    expect(await totals(47)).toEqual([null, null]);
    expect((await held("transactions", 47)).data).toMatchObject({ isDeleted: true, transactionHash: "DELETED_47_golden-47" });

    await trash(48, 1);
    expect(await totals(46)).toEqual([null, null]);
    expect(await shown(46)).toEqual([null, null]);

    await restore(47, 2);
    expect(await totals(46)).toEqual(["300", null]);
    expect(await totals(47)).toEqual([null, "300"]);
    await restore(48, 3);
    expect(await totals(46)).toEqual(["360", null]);
    expect((await income()).expenses.toFixed()).toBe(start.expenses.toFixed());
  });
});

describe("one refund over several purchases", () => {
  it("trashing a purchase frees its part of the refund; trashing the refund leaves every purchase", async () => {
    await trash(46);
    expect(await totals(48)).toEqual([null, "40"]);
    expect(await totals(47)).toEqual([null, null]);
    expect(await totals(49)).toEqual(["440", null]);
    await restore(46, 1);
    expect(await totals(48)).toEqual([null, "100"]);
    expect(await totals(47)).toEqual([null, "300"]);
    expect(await totals(46)).toEqual(["360", null]);

    await trash(48, 2);
    expect(await totals(46)).toEqual(["300", null]);
    expect(await totals(49)).toEqual(["400", null]);
    await restore(48, 3);
    expect(await totals(46)).toEqual(["360", null]);
    expect(await totals(49)).toEqual(["440", null]);
    expect(await totals(48)).toEqual([null, "100"]);
  });
});

describe("both sides trashed", () => {
  for (const [first, second] of [[51, 52], [52, 51]] as const) {
    for (const [back, last] of [[51, 52], [52, 51]] as const) {
      it(`${first} then ${second}, restored ${back} then ${last}`, async () => {
        await trash(first);
        expect(await totals(second)).toEqual([null, null]);
        const gone = await held("transactions", first);
        await trash(second, 1);
        // The side already in the trash isn't written again.
        expect((await held("transactions", first)).rev).toBe(gone.rev);

        await restore(back, 2);
        // Its other side is still in the trash, so nothing counts yet.
        expect(await totals(back)).toEqual([null, null]);
        await restore(last, 3);
        expect(await totals(51)).toEqual(["30", null]);
        expect(await totals(52)).toEqual([null, "30"]);
        expect(await shown(51)).toEqual(["30", null]);
        expect((await held("refund_links", 4)).deleted).toBe(false);
      });
    }
  }
});

describe("what is written", () => {
  it("is worked out from the links, not from the stored total", async () => {
    const r = root();
    txIn(r)(46).refundedTotal = "999";
    await importBackup(db, A, r, at(-500));
    await trash(47);
    expect(await totals(46)).toEqual(["60", null]);
    await restore(47, 1);
    expect(await totals(46)).toEqual(["360", null]);
  });

  it("keeps the larger scale, as BigDecimal adds", () => {
    expect(sumOrNull(["12.50", "7.5", "1"])).toBe("21.00");
    expect(sumOrNull(["0.1", "0.2"])).toBe("0.3");
    expect(sumOrNull([])).toBeNull();
  });

  it("touches nothing else: no other user's rows, and no extra row for one with no money back", async () => {
    const all = (user: string) => db.select().from(s.syncRows).where(eq(s.syncRows.userId, user));
    const pages = (user: string) => db.select().from(s.transactions).where(eq(s.transactions.userId, user));
    const b = [await all(B), await pages(B)];
    const a = new Map((await all(A)).map((x) => [x.syncId, x.rev]));
    await trash(47);
    const changed = (await all(A)).filter((x) => x.tbl !== "account_balances" && a.get(x.syncId) !== x.rev);
    expect(changed.map((x) => x.data!.id).sort()).toEqual([46, 47]);
    await trash(45, 1);
    const now = (await all(A)).filter((x) => x.tbl === "transactions" && x.changedAt === T0 + 1);
    expect(now.map((x) => x.data!.id)).toEqual([45]);
    await restore(47, 2);
    expect([await all(B), await pages(B)]).toEqual(b);
  });
});

describe("a restore whose link no longer fits (dropBrokenLinks)", () => {
  /** 47 is in the trash; meanwhile the purchase it paid changed on the phone. */
  async function purchaseChanged(fields: Row) {
    await trash(47);
    const p = await held("transactions", 46);
    const phone = await FakePhone.paired(db, A);
    await phone.pullAll();
    const r = await phone.push([{ tbl: "transactions", syncId: p.syncId, op: "upsert", changedAt: T0 + 10, data: { ...p.data, ...fields } }], {}, undefined, at(10));
    expect(r.body.results).toMatchObject([{ status: "applied" }]);
    return phone;
  }

  for (const [why, fields] of [
    ["the amount is below its money back", { amount: "350" }],
    ["it is in another currency", { currency: "USD" }],
    ["it is split with people now", { lentSharesTotal: "100" }],
  ] as [string, Row][]) {
    it(`goes when ${why}`, async () => {
      const phone = await purchaseChanged(fields);
      await restore(47, 20);
      expect((await held("refund_links", 1)).deleted).toBe(true);
      expect(await totals(47)).toEqual([null, null]);
      expect(await totals(46)).toEqual(["60", null]);
      // The other refund's link isn't the restored row's, so it stays.
      expect((await held("refund_links", 2)).deleted).toBe(false);
      await phone.pullAll();
      expect(phone.rows.get(`refund_links/${seedSyncId("refund_links", "1")}`)).toBeNull();
    });
  }

  it("goes when the refund was put toward a goal", async () => {
    const r = root();
    r.database.goal_contributions!.push({ ...(r.database.goal_contributions![0] ?? { goalId: 1, amount: "1" }), id: 900, transactionId: 50 });
    await importBackup(db, A, r, at(-500));
    await trash(49);
    await restore(49, 1);
    expect((await held("refund_links", 3)).deleted).toBe(true);
    expect(await totals(49)).toEqual(["40", null]);
    expect(await totals(50)).toEqual([null, null]);
  });

  it("stays when it fits", async () => {
    await purchaseChanged({ amount: "360" });
    await restore(47, 20);
    expect((await held("refund_links", 1)).deleted).toBe(false);
    expect(await totals(46)).toEqual(["360", null]);
  });
});

describe("a split bill (11, 400 of it lent on loan 2)", () => {
  it("is restored as it was; with its loan deleted meanwhile, the whole bill is yours again", async () => {
    const before = (await held("transactions", 11)).data!;
    const loan = await held("loans", 2), share = await held("loan_shares", 1);
    await trash(11);
    // Trashing a bill leaves the debt standing, as on the phone.
    expect((await held("loans", 2)).rev).toBe(loan.rev);
    expect((await held("loan_shares", 1)).rev).toBe(share.rev);
    await restore(11, 1);
    expect((await held("transactions", 11)).data).toMatchObject({ lentSharesTotal: before.lentSharesTotal });

    await trash(11, 2);
    const phone = await FakePhone.paired(db, A);
    await phone.pullAll();
    await phone.push(["loan_shares", "loans"].map((tbl) => ({
      tbl, syncId: (tbl === "loans" ? loan : share).syncId, op: "delete", changedAt: T0 + 5,
    })), {}, undefined, at(5));
    await restore(11, 10);
    expect((await held("transactions", 11)).data!.lentSharesTotal).toBeNull();
    expect((await transactionDetail(db, A, 11))!.tx.lentSharesTotal).toBeNull();
  });
});

describe("what a trash leaves alone, as on the phone", () => {
  it("a bill somebody else paid keeps its debt, and a bill paid back keeps its mark", async () => {
    const r = root();
    Object.assign(txIn(r)(45), { reimbursementStatus: "REIMBURSED", reimbursedById: 52 });
    await importBackup(db, A, r, at(-500));
    const owed = [await held("loans", 12), await syncOf("borrowed_bills", "53"), await held("transactions", 45)];
    await trash(53);
    await trash(52, 1);
    expect([await held("loans", 12), await syncOf("borrowed_bills", "53"), await held("transactions", 45)]).toEqual(owed);
  });
});

describe("with a phone paired", () => {
  it("both sides reach it in one pull, and sending them back changes and logs nothing", async () => {
    const phone = await FakePhone.paired(db, A);
    await phone.pullAll();
    await trash(47);
    const pulled = ((await phone.pullOnce()).body.changes as (Change & { deviceId: string | null })[]).filter((c) => c.tbl === "transactions");
    expect(pulled.map((c) => [c.op, c.data?.id ?? null, c.deviceId]).sort()).toEqual([["delete", 47, null], ["upsert", 46, null]]);
    const purchase = pulled.find((c) => c.op === "upsert")!;
    expect(purchase.data).toMatchObject({ refundedTotal: "60" });
    await phone.pullAll();

    const rev = (await held("transactions", 46)).rev;
    await phone.push([
      { tbl: "transactions", syncId: purchase.syncId, op: "upsert", changedAt: T0 + 100, data: purchase.data },
      { tbl: "transactions", syncId: seedSyncId("transactions", "47"), op: "delete", changedAt: T0 + 100 },
    ], {}, undefined, at(100));
    expect((await held("transactions", 46)).rev).toBe(rev);
    expect(await conflictCount(db, A, at(200))).toBe(0);
  });

  it("a row the phone trashed, restored on the site, counts again on both sides", async () => {
    const phone = await FakePhone.paired(db, A);
    await phone.pullAll();
    // The phone's own trash: the delete, and the purchase it re-derived.
    const p = await held("transactions", 46);
    await phone.push([
      { tbl: "transactions", syncId: seedSyncId("transactions", "47"), op: "delete", changedAt: T0 },
      { tbl: "transactions", syncId: p.syncId, op: "upsert", changedAt: T0, data: { ...p.data, refundedTotal: "60" } },
    ], {}, undefined, at());
    await restore(47, 10);
    expect(await totals(46)).toEqual(["360", null]);
    expect(await totals(47)).toEqual([null, "300"]);
  });
});

describe("\"Use this version\" on a conflict", () => {
  /** An older change from the phone loses to the site's edit of [id] and is logged. */
  async function lost(change: (data: Row) => Partial<Change>, tbl = "transactions", id = 47) {
    const phone = await FakePhone.paired(db, A);
    const row = await held(tbl, id);
    const r = await phone.push([{ tbl, syncId: row.syncId, op: "upsert", changedAt: T0 - 60_000, ...change(row.data!) } as Change], {}, undefined, at(5));
    expect(r.body.results).toMatchObject([{ status: "stale" }]);
    return (await conflictList(db, A, at(5)))[0]!.id;
  }

  it("a delete takes its money back off the purchase, as a trash does", async () => {
    await editTransaction(db, A, 47, { description: "Edited here" }, LOCAL, at());
    const id = await lost(() => ({ op: "delete", data: undefined }));
    await useConflict(db, A, id, at(10), LOCAL);
    expect((await held("transactions", 47)).deleted).toBe(true);
    expect(await totals(46)).toEqual(["60", null]);
  });

  it("a live version of a trashed row counts again", async () => {
    await trash(47);
    // The phone's version still says what was true then; the totals follow the links.
    const id = await lost((d) => ({ data: { ...d, isDeleted: false, transactionHash: "golden-47", refundLinkedTotal: "1" } }));
    await useConflict(db, A, id, at(10), LOCAL);
    expect(await totals(47)).toEqual([null, "300"]);
    expect(await totals(46)).toEqual(["360", null]);
  });

  it("an old version of a purchase keeps the totals its links have now", async () => {
    await trash(47);
    const id = await lost((d) => ({ data: { ...d, category: "Food", refundedTotal: "360" } }), "transactions", 46);
    await useConflict(db, A, id, at(10), LOCAL);
    expect((await held("transactions", 46)).data).toMatchObject({ category: "Food", refundedTotal: "60" });
  });
});
