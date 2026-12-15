import { readFileSync } from "node:fs";
import { beforeEach, describe, expect, it } from "vitest";
import type { Db } from "../db";
import { addUser, testDb } from "../testing";
import { activityList } from "./activity";
import { type Change, FakePhone } from "./fake-phone";
import { importBackup } from "./seed";
import { SYNC_TABLES, seedSyncId } from "./tables";

/**
 * What a person does that isn't a listed row (brief 2, item 2): account settings and balances set
 * by hand, a transaction's splits, tags, people, money back and goals, and the rest as a plain line.
 * The batches are shaped as the phone sends them (SyncEngine.send: every pending row, tables in
 * SyncRows.ALL order, 500 a batch). Made-up data only.
 */

const A = "user-a";
const T0 = 1_796_000_000_000;
const at = (ms = 0) => new Date(T0 + ms);
type Root = { database: Record<string, Record<string, unknown>[]> };
const golden = () => JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as Root;
const goldenRows = (tbl: string) => golden().database[tbl]!;
const goldenRow = (tbl: string, id: number) => goldenRows(tbl).find((r) => r.id === id)!;
const sid = (tbl: string, id: number | string) => seedSyncId(tbl as never, String(id));
const up = (tbl: string, data: Record<string, unknown>, ms = 0, syncId = sid(tbl, data.id as number)): Change => ({ tbl, syncId, op: "upsert", changedAt: T0 + ms, data });
const del = (tbl: string, syncId: string, ms = 0): Change => ({ tbl, syncId, op: "delete", changedAt: T0 + ms });
const uuid = (n: number) => `66666666-6666-4666-8666-${String(n).padStart(12, "0")}`;
/** The rows of one account, as the backup has them. */
const accountRows = (bank: string, last4: string) => goldenRows("account_balances").filter((r) => r.bankName === bank && r.accountLast4 === last4);

let db: Db;
let phone: FakePhone;
let start: number;
beforeEach(async () => {
  db = await testDb();
  await addUser(db, A);
  await importBackup(db, A, golden(), at(-1000));
  phone = await FakePhone.paired(db, A, "Pixel 9");
  await phone.pullAll();
  start = (await activityList(db, A)).entries.length;
});
const push = (changes: Change[], ms = 0) => phone.push(changes, { seenRev: phone.since }, undefined, at(ms));
/** The entries this test's pushes made, newest first. */
const made = async () => { const all = (await activityList(db, A)).entries; return all.slice(0, all.length - start); };

describe("accounts", () => {
  it("a setting the phone writes on every row of an account is one entry, also across batches", async () => {
    // AccountBalanceDao.setAccountHidden: UPDATE … WHERE bank_name AND account_last4.
    const rows = accountRows("Alpha Bank", "1111").map((r) => up("account_balances", { ...r, isHidden: true }));
    await push(rows.slice(0, 3), 0);
    await push(rows.slice(3), 1); // the rest in the next batch, as a big account would go
    const e = await made();
    expect(e).toHaveLength(1);
    expect(e[0]).toMatchObject({ tbl: "account_balances", action: "changed", label: "Alpha Bank 1111", undo: "none",
      info: { fields: { isHidden: [false, true] }, account: ["Alpha Bank", "1111"], rows: 5, currency: "INR" } });
    expect(e[0]!.reason).toMatch(/on your phone/);
  });

  it("several settings saved together (group, icon, note, low-balance alert, card limit, due day) are one entry", async () => {
    const rows = accountRows("Alpha Bank", "2222").map((r) => up("account_balances", {
      ...r, accountGroup: "Cards", accountIcon: "card", accountNote: "Made-up note", lowBalanceThreshold: "500", creditLimit: "100000", cardDueDay: 5,
    }));
    await push(rows);
    const [e, ...rest] = await made();
    expect(rest).toHaveLength(0);
    expect(Object.keys(e!.info.fields as object).sort()).toEqual(["accountGroup", "accountIcon", "accountNote", "cardDueDay", "creditLimit", "lowBalanceThreshold"]);
  });

  it("a rename (bank name) is one entry under the old name's account", async () => {
    await push(accountRows("Delta Bank", "5555").map((r) => up("account_balances", { ...r, bankName: "Delta Savings" })));
    const [e] = await made();
    expect(e).toMatchObject({ label: "Delta Savings 5555", info: { fields: { bankName: ["Delta Bank", "Delta Savings"] }, account: ["Delta Bank", "5555"] } });
  });

  it("Update balance on an SMS-tracked account: a new MANUAL row is a balance set by hand", async () => {
    // setCurrentBalance: insertBalance(MANUAL, the latest row's settings).
    const latest = goldenRow("account_balances", 5);
    await push([up("account_balances", { ...latest, id: 500, balance: "71000", sourceType: "MANUAL", timestamp: "2026-11-30T09:00:00", transactionId: null }, 0, uuid(1))]);
    const [e] = await made();
    expect(e).toMatchObject({ label: "Alpha Bank 1111", info: { fields: { balance: ["70000.25", "71000"] }, currency: "INR" } });
  });

  it("Update balance on a hand-kept account: the opening and the current row move, one entry in its own currency", async () => {
    // setManualCurrentBalance: ensureManualOpening, the opening back-solved, the MANUAL row rewritten.
    const current = goldenRow("account_balances", 9);
    await push([
      up("account_balances", { ...goldenRow("account_balances", 8), id: 501, sourceType: "OPENING", balance: "1800", timestamp: "2026-01-01T00:00:00" }, 0, uuid(2)),
      up("account_balances", { ...current, balance: "1800", timestamp: "2026-11-30T09:00:00" }),
    ]);
    const all = await made();
    expect(all).toHaveLength(1);
    expect(all[0]).toMatchObject({ label: "Beta Bank 3333", info: { fields: { balance: ["1500.75", "1800"] }, currency: "USD" } });
  });

  it("balance rows that follow a transaction or an SMS stay unlisted", async () => {
    const tx = { ...goldenRow("transactions", 2), id: 900, transactionHash: "h900", amount: "100" };
    await push([
      up("account_balances", { ...goldenRow("account_balances", 5), id: 502, balance: "69900.25", sourceType: "TRANSACTION", transactionId: 900, timestamp: "2026-11-30T09:00:00" }, 0, uuid(3)),
      up("transactions", tx, 0, uuid(4)),
    ]);
    const e = await made();
    expect(e.map((x) => `${x.tbl}/${x.action}`)).toEqual(["transactions/added"]);
    expect(e[0]!.info.also).toEqual(["balance"]);

    // A balance SMS alone (no transaction): its row follows the SMS, nothing to list.
    await push([up("account_balances", { ...goldenRow("account_balances", 12), id: 503, balance: "9000", sourceType: "SMS_BALANCE", timestamp: "2026-11-30T10:00:00" }, 5, uuid(5))], 5);
    expect(await made()).toHaveLength(1);
  });

  it("a transaction's balance move in the batch before it (the phone sends balances first) isn't left as set by hand", async () => {
    // recomputeManualBalance after a hand-kept account's transaction: the MANUAL row moves.
    await push([up("account_balances", { ...goldenRow("account_balances", 9), balance: "1400.75", timestamp: "2026-11-30T09:00:00" })], 0);
    expect((await made())[0]!.info.fields).toEqual({ balance: ["1500.75", "1400.75"] });
    await push([up("transactions", { ...goldenRow("transactions", 2), id: 901, transactionHash: "h901", amount: "100", currency: "USD", bankName: "Beta Bank", accountNumber: "3333" }, 1, uuid(6))], 1_000);
    expect((await made()).map((x) => `${x.tbl}/${x.action}`)).toEqual(["transactions/added"]);
  });
});

describe("a transaction's links: one entry on it", () => {
  it("category splits: 'Split into 3 categories', not one entry per split row", async () => {
    const tx = goldenRow("transactions", 2);
    await push([1, 2, 3].map((n) => up("transaction_splits", { id: 100 + n, transactionId: 2, category: `Part ${n}`, amount: "400", createdAt: "2026-11-30T09:00:00" }, 0, uuid(10 + n))));
    const e = await made();
    expect(e).toHaveLength(1);
    expect(e[0]).toMatchObject({ tbl: "transactions", syncId: sid("transactions", 2), label: tx.merchantName, action: "changed", undo: "none", info: { links: { splits: 3 }, amount: tx.amount, currency: "INR" } });
    // Removing them: the split is gone.
    await push([1, 2, 3].map((n) => del("transaction_splits", uuid(10 + n), 5)), 5);
    expect((await made())[0]!.info.links).toEqual({ splits: 0 });
  });

  it("tags: 'Tags: +Trip', with the new tag listed too", async () => {
    await push([up("tags", { id: 50, name: "Trip", createdAt: "2026-11-30T09:00:00" }, 0, uuid(20)), up("transaction_tag_cross_refs", { transactionId: 2, tagId: 50 }, 0, uuid(21))]);
    const e = await made();
    expect(e.map((x) => `${x.tbl}/${x.action}`).sort()).toEqual(["tags/added", "transactions/changed"]);
    expect(e.find((x) => x.tbl === "transactions")!.info.links).toEqual({ tagsAdded: ["Trip"] });
    await push([del("transaction_tag_cross_refs", uuid(21), 5)], 5);
    expect((await made())[0]!.info.links).toEqual({ tagsRemoved: ["Trip"] });
  });

  it("split with people: one entry with the number of people; the loans it writes follow", async () => {
    const tx = goldenRow("transactions", 3);
    await push([
      up("loans", { id: 40, personName: "Person A", personId: 1, direction: "LENT", originalAmount: "100", remainingAmount: "100", currency: "INR", status: "ACTIVE", note: null, createdAt: "2026-11-30T09:00:00", updatedAt: "2026-11-30T09:00:00", settledAt: null }, 0, uuid(30)),
      up("loans", { ...goldenRow("loans", 5), originalAmount: "3100", remainingAmount: "3100" }),
      up("loan_shares", { id: 60, transactionId: 3, loanId: 40, amount: "100", createdAt: "2026-11-30T09:00:00" }, 0, uuid(31)),
      up("loan_shares", { id: 61, transactionId: 3, loanId: 5, amount: "100", createdAt: "2026-11-30T09:00:00" }, 0, uuid(32)),
      up("transactions", { ...tx, lentSharesTotal: "200" }),
    ]);
    const e = await made();
    expect(e).toHaveLength(1);
    expect(e[0]).toMatchObject({ syncId: sid("transactions", 3), info: { links: { people: 2 }, also: ["loan"] } });
  });

  it("money back linked: one entry on the purchase with the amount in its currency", async () => {
    await push([
      up("refund_links", { id: 70, purchaseId: 2, refundId: 47, amount: "200", createdAt: "2026-11-30T09:00:00" }, 0, uuid(40)),
      up("transactions", { ...goldenRow("transactions", 2), refundedTotal: "200" }),
      up("transactions", { ...goldenRow("transactions", 47), refundLinkedTotal: "500" }),
    ]);
    const e = await made();
    expect(e).toHaveLength(1);
    expect(e[0]).toMatchObject({ syncId: sid("transactions", 2), info: { links: { moneyBack: [{ amount: "200", linked: true }] }, currency: "INR" } });
  });

  it("a goal contribution from a transaction: on the transaction, with the goal's name; one made by hand: a line on the goal", async () => {
    await push([up("goals", { id: 80, uid: "g80", name: "New laptop", targetAmount: "1000", currency: "USD", dueDate: "2027-06-01", color: "#1565C0", alreadySaved: "0", isArchived: false, createdAt: "2026-11-30T09:00:00", updatedAt: "2026-11-30T09:00:00" }, 0, uuid(50))]);
    await push([up("goal_contributions", { id: 90, uid: "c90", goalId: 80, amount: "12", date: "2026-11-30", note: null, originalAmount: "1000", originalCurrency: "INR", transactionId: 2, createdAt: "2026-11-30T09:00:00", updatedAt: "2026-11-30T09:00:00" }, 1, uuid(51))], 1);
    const [e] = await made();
    expect(e).toMatchObject({ syncId: sid("transactions", 2), info: { links: { goals: [{ name: "New laptop", amount: "12", currency: "USD", removed: false }] } } });
    await push([up("goal_contributions", { id: 91, uid: "c91", goalId: 80, amount: "5", date: "2026-11-30", note: null, originalAmount: null, originalCurrency: null, transactionId: null, createdAt: "2026-11-30T09:00:00", updatedAt: "2026-11-30T09:00:00" }, 2, uuid(52))], 2);
    expect((await made())[0]).toMatchObject({ tbl: "goal_contributions", info: { plain: true, rows: 1 } });
  });

  it("a split group bill, a bill someone else paid, a trip exclusion: on their transaction", async () => {
    await push([up("people_group_bills", { transactionId: 2, groupId: 1 }, 0, uuid(60))]);
    expect((await made())[0]!.info.links).toEqual({ group: { name: "Group One", removed: false } });
    await push([up("borrowed_bills", { transactionId: 2, loanId: 12, amount: "100", billTotal: "1200.50" }, 1, uuid(61))], 1);
    expect((await made())[0]!.info.links).toEqual({ paidBy: { amount: "100", removed: false } });
    await push([up("transaction_groups", { id: 3, name: "Goa", note: null, createdAt: "2026-11-30T09:00:00", updatedAt: "2026-11-30T09:00:00", tripStart: null, tripEnd: null }, 2, uuid(62)),
      up("trip_exclusions", { groupId: 3, transactionHash: String(goldenRow("transactions", 2).transactionHash) }, 2, uuid(63))], 2);
    const e = await made();
    expect(e.slice(0, 2).map((x) => `${x.tbl}/${x.action}`).sort()).toEqual(["transaction_groups/added", "transactions/changed"]);
    expect(e.find((x) => x.tbl === "transactions")!.info.links).toEqual({ trip: { name: "Goa", left: true } });
  });

  it("links written with a new transaction are part of its add", async () => {
    await push([
      up("transactions", { ...goldenRow("transactions", 2), id: 902, transactionHash: "h902" }, 0, uuid(70)),
      up("transaction_splits", { id: 110, transactionId: 902, category: "Food", amount: "600", createdAt: "2026-11-30T09:00:00" }, 0, uuid(71)),
    ]);
    expect((await made()).map((x) => `${x.tbl}/${x.action}`)).toEqual(["transactions/added"]);
  });
});

describe("the rest", () => {
  it("settings: a plain 'Settings changed' line", async () => {
    // A setting the site keeps (the budget cycle's start day); device-local ones are dropped before storing, so they log nothing.
    await push([up("preferences", { ...(golden() as unknown as { preferences: Record<string, unknown> }).preferences, settings: { ints: { budget_cycle_start_day: 5 } } }, 0, sid("preferences", "settings"))]);
    const [e] = await made();
    expect(e).toMatchObject({ tbl: "preferences", action: "changed", info: { plain: true } });
  });

  it("a budget's categories without the budget: a plain line; with it: part of its entry", async () => {
    await push([up("budget_categories", { id: 5, budgetId: 9, categoryName: "Food", budgetAmount: "100", matchType: null }, 0, uuid(80))]);
    expect((await made())[0]).toMatchObject({ tbl: "budget_categories", info: { plain: true } });
    await push([up("budgets", { id: 10, name: "Monthly", createdAt: "2026-11-30T09:00:00", updatedAt: "2026-11-30T09:00:00" }, 5, uuid(81)),
      up("budget_categories", { id: 6, budgetId: 10, categoryName: "Food", budgetAmount: "100", matchType: null }, 5, uuid(82))], 5);
    expect((await made())[0]).toMatchObject({ tbl: "budgets", action: "added", label: "Monthly" });
    expect((await made())).toHaveLength(2);
  });

  it("a custom exchange rate is listed; a fetched one, a rule applying, a month's snapshot are not", async () => {
    await push([up("exchange_rates", { ...goldenRow("exchange_rates", 1), rate: "84.10", isCustomRate: true })]);
    expect((await made())[0]).toMatchObject({ tbl: "exchange_rates", label: "USD → INR", info: { fields: { rate: ["83.25", "84.10"], isCustomRate: [false, true] } } });
    await push([
      up("exchange_rates", { ...goldenRow("exchange_rates", 2), rate: "1.5" }, 5),
      up("rule_applications", { id: "ra-1", ruleId: "r1", transactionId: "2", appliedAt: "2026-11-30T09:00:00" }, 5, uuid(90)),
      up("budget_month_snapshots", { id: 1, budgetId: 1, month: "2026-11" }, 5, uuid(91)),
    ], 5);
    expect(await made()).toHaveLength(1);
  });

  it("every synced table has a place in the plan", () => {
    const plan = readFileSync("../docs/activity-log-plan.md", "utf8");
    for (const t of SYNC_TABLES) expect(plan, t).toContain(`\`${t}\``);
  });
});
