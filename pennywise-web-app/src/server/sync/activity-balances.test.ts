import { readFileSync } from "node:fs";
import { beforeEach, describe, expect, it } from "vitest";
import type { Db } from "../db";
import { addUser, testDb } from "../testing";
import { activityList } from "./activity";
import { type Change, FakePhone } from "./fake-phone";
import { importBackup } from "./seed";
import { seedSyncId } from "./tables";

/**
 * A balance set by hand, told by the balance rows themselves (brief 3), not by whether the same
 * sync brought a transaction or an SMS: the phone pushes everything pending in one sync, so Update
 * balance and an SMS before the next sync come together. The rows, as AccountBalanceRepository
 * writes them:
 *
 * - setManualCurrentBalance (kept by hand): the OPENING row's balance moves, the MANUAL row with it;
 * - recomputeManualBalance / settleManualBalances (a transaction): only the MANUAL row moves;
 * - setCurrentBalance on an SMS-tracked account: a new MANUAL row, no OPENING row;
 * - anchorManualBalanceToSms (a wallet SMS): OPENING and MANUAL move, the MANUAL row 1 ns after the SMS's row.
 *
 * Made-up data only.
 */

const A = "user-a";
const T0 = 1_796_000_000_000;
const at = (ms = 0) => new Date(T0 + ms);
type Root = { database: Record<string, Record<string, unknown>[]> };
const golden = () => JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as Root;
const goldenRow = (tbl: string, id: number) => golden().database[tbl]!.find((r) => r.id === id)!;
const sid = (tbl: string, id: number) => seedSyncId(tbl as never, String(id));
const up = (tbl: string, data: Record<string, unknown>, ms = 0, syncId = sid(tbl, data.id as number)): Change => ({ tbl, syncId, op: "upsert", changedAt: T0 + ms, data });
const uuid = (n: number) => `77777777-7777-4777-8777-${String(n).padStart(12, "0")}`;

/** A new transaction on [bank] [account] (none for a wallet's), from an SMS when [sms]. */
const newTx = (n: number, bank: string, account: string | null, currency: string, sms: boolean, ms = 0): Change => up("transactions", {
  ...goldenRow("transactions", 2), id: 3000 + n, transactionHash: `h3${n}`, amount: "100", currency, bankName: bank, accountNumber: account,
  ...(sms ? { smsBody: "Made-up SMS text", smsSender: "XX-BANKSM" } : { smsBody: null, smsSender: null }),
}, ms, uuid(100 + n));
/** The new TRANSACTION balance row an SMS on [bank] [account] writes. */
const smsRow = (n: number, base: Record<string, unknown>, balance: string, timestamp: string, ms = 0): Change =>
  up("account_balances", { ...base, id: 4000 + n, balance, timestamp, sourceType: "TRANSACTION", transactionId: 3000 + n, smsSource: "Made-up SMS text" }, ms, uuid(200 + n));

// Alpha Bank 1111: SMS-tracked (latest golden row 5, 70000.25 INR).
const alphaLatest = () => goldenRow("account_balances", 5);
/** setCurrentBalance on Alpha 1111: a new MANUAL row. */
const alphaByHand = (balance: string, ms = 0): Change =>
  up("account_balances", { ...alphaLatest(), id: 600, balance, sourceType: "MANUAL", timestamp: "2026-11-30T09:00:00", transactionId: null }, ms, uuid(1));

// Beta Bank 3333: kept by hand (golden MANUAL row 9, 1500.75 USD), with the OPENING row ensureManualOpening gave it.
const BETA_OPENING = uuid(2);
const betaOpening = (balance: string, ms = 0): Change =>
  up("account_balances", { ...goldenRow("account_balances", 9), id: 601, sourceType: "OPENING", balance, timestamp: "2026-09-05T09:59:59.999999999" }, ms, BETA_OPENING);
const betaManual = (balance: string, ms = 0, timestamp = "2026-11-30T09:00:00"): Change => up("account_balances", { ...goldenRow("account_balances", 9), balance, timestamp }, ms);

// A wallet kept by hand: OPENING and MANUAL, as seedManualAccount writes them.
const walletBase = { ...goldenRow("account_balances", 13), bankName: "Made-up Wallet", accountLast4: "WALLET", currency: "INR", accountType: "WALLET" };
const WALLET_OPENING = uuid(3), WALLET_MANUAL = uuid(4);
const walletOpening = (balance: string, ms = 0): Change => up("account_balances", { ...walletBase, id: 602, sourceType: "OPENING", balance, timestamp: "2026-11-20T09:59:59" }, ms, WALLET_OPENING);
const walletManual = (balance: string, timestamp: string, ms = 0): Change => up("account_balances", { ...walletBase, id: 603, sourceType: "MANUAL", balance, timestamp }, ms, WALLET_MANUAL);

let db: Db;
let phone: FakePhone;
let start: number;
const SETUP = -10 * 60_000;
beforeEach(async () => {
  db = await testDb();
  await addUser(db, A);
  await importBackup(db, A, golden(), at(-60 * 60_000));
  phone = await FakePhone.paired(db, A, "Pixel 9");
  await phone.pullAll();
  // The setup, ten minutes before: Beta's opening anchor, and the wallet.
  await push([betaOpening("1546.74", SETUP)], SETUP);
  await push([walletOpening("500", SETUP + 1), walletManual("500", "2026-11-20T10:00:00", SETUP + 1)], SETUP + 1);
  start = (await activityList(db, A)).entries.length;
});
const push = (changes: Change[], ms = 0) => phone.push(changes, { seenRev: phone.since }, undefined, at(ms));
/** The entries this test's pushes made, newest first. */
const made = async () => { const all = (await activityList(db, A)).entries; return all.slice(0, all.length - start); };
const balances = async () => (await made()).filter((e) => e.tbl === "account_balances");
const summary = async () => (await made()).map((e) => `${e.tbl}/${e.action}${e.tbl === "account_balances" ? ` ${e.label}` : ""}`).sort();

describe("a balance set by hand, with a transaction in the same sync", () => {
  it("SMS-tracked account, plus an SMS transaction on another account", async () => {
    await push([alphaByHand("71000"), smsRow(1, goldenRow("account_balances", 12), "9899", "2026-11-30T09:01:00"), newTx(1, "Delta Bank", "5555", "INR", true)]);
    const [e] = await balances();
    expect(e).toMatchObject({ label: "Alpha Bank 1111", info: { fields: { balance: ["70000.25", "71000"] }, currency: "INR" } });
    expect(await summary()).toEqual(["account_balances/changed Alpha Bank 1111", "transactions/added"]);
  });

  it("hand-kept account, plus an SMS transaction on another account", async () => {
    await push([betaOpening("1846.74"), betaManual("1800"), smsRow(1, goldenRow("account_balances", 12), "9899", "2026-11-30T09:01:00"), newTx(1, "Delta Bank", "5555", "INR", true)]);
    const [e] = await balances();
    expect(e).toMatchObject({ label: "Beta Bank 3333", info: { fields: { balance: ["1500.75", "1800"] }, currency: "USD" } });
    expect(e!.info.guessed).toBeUndefined();
  });

  it("SMS-tracked account, plus a transaction on the same account", async () => {
    await push([alphaByHand("71000"), smsRow(1, alphaLatest(), "70900", "2026-11-30T09:05:00"), newTx(1, "Alpha Bank", "1111", "INR", true)]);
    const [e] = await balances();
    expect(e).toMatchObject({ label: "Alpha Bank 1111", info: { fields: { balance: ["70000.25", "71000"] } } });
  });

  it("hand-kept account, plus a transaction on the same account (by hand, then the transaction's recompute)", async () => {
    await push([betaOpening("1846.74"), betaManual("1700"), newTx(1, "Beta Bank", "3333", "USD", false)]);
    const [e] = await balances();
    expect(e).toMatchObject({ label: "Beta Bank 3333", info: { fields: { balance: ["1500.75", "1700"] }, currency: "USD" } });
    expect(await summary()).toEqual(["account_balances/changed Beta Bank 3333", "transactions/added"]);
  });

  it("two hand-set balances on two accounts in one sync, with an SMS: two entries", async () => {
    await push([alphaByHand("71000"), betaOpening("1846.74"), betaManual("1800"), newTx(1, "Delta Bank", "5555", "INR", true)]);
    expect((await balances()).map((e) => e.label).sort()).toEqual(["Alpha Bank 1111", "Beta Bank 3333"]);
  });

  it("set by hand, then an SMS in the next batch of the same sync: the entry stays", async () => {
    await push([alphaByHand("71000")], 0);
    await push([smsRow(1, alphaLatest(), "70900", "2026-11-30T09:05:00", 1), newTx(1, "Alpha Bank", "1111", "INR", true, 1)], 1_000);
    expect((await balances()).map((e) => e.label)).toEqual(["Alpha Bank 1111"]);
  });
});

describe("a transaction alone: its balance move isn't set by hand", () => {
  it("the MANUAL row in the batch before the transaction", async () => {
    await push([betaManual("1400.75")], 0);
    await push([newTx(1, "Beta Bank", "3333", "USD", false, 1)], 1_000);
    expect(await summary()).toEqual(["transactions/added"]);
  });

  it("in the same batch", async () => {
    await push([betaManual("1400.75"), newTx(1, "Beta Bank", "3333", "USD", false)]);
    const e = await made();
    expect(e.map((x) => `${x.tbl}/${x.action}`)).toEqual(["transactions/added"]);
    expect(e[0]!.info.also).toEqual(["balance"]);
  });

  it("in the batch after (more than two minutes later too)", async () => {
    await push([newTx(1, "Beta Bank", "3333", "USD", false)], 0);
    await push([betaManual("1400.75", 1)], 5 * 60_000);
    expect(await summary()).toEqual(["transactions/added"]);
  });

  it("settleManualBalances after a sync: the MANUAL row alone", async () => {
    await push([betaManual("1450")], 0);
    expect(await made()).toEqual([]);
  });

  it("a new MANUAL row on an account with an OPENING row: a recompute, not set by hand", async () => {
    // writeManualCurrentRow inserts a MANUAL row when it finds none; the OPENING row is already up.
    await push([up("account_balances", { ...walletBase, id: 604, sourceType: "MANUAL", balance: "400", timestamp: "2026-11-30T09:00:00" }, 0, uuid(5))], 0);
    expect(await made()).toEqual([]);
  });
});

describe("a wallet SMS on a wallet kept by hand (anchorManualBalanceToSms)", () => {
  const sms = (ms = 0) => smsRow(1, walletBase, "450", "2026-11-30T09:00", ms);
  const anchored = (ms = 0) => [walletOpening("550", ms), walletManual("450", "2026-11-30T09:00:00.000000001", ms)];
  const walletTx = (ms = 0) => newTx(1, "Made-up Wallet", null, "INR", true, ms);

  it("its rows and the transaction in one batch: only the transaction", async () => {
    await push([sms(), ...anchored(), walletTx()]);
    expect(await summary()).toEqual(["transactions/added"]);
  });

  it("the SMS's own row in an earlier batch: still recognised", async () => {
    await push([sms()], 0);
    await push([...anchored(1), walletTx(1)], 1_000);
    expect(await summary()).toEqual(["transactions/added"]);
  });

  it("Update balance on the wallet is still set by hand (stamped now, not 1 ns after an SMS)", async () => {
    await push([walletOpening("700"), walletManual("700", "2026-11-30T09:00:00.123"), walletTx()]);
    const [e] = await balances();
    expect(e).toMatchObject({ label: "Made-up Wallet WALLET", info: { fields: { balance: ["500", "700"] } } });
  });
});

describe("where the rows can't tell (a new OPENING row): the old rule, for that account only", () => {
  // Kappa 4321: an account kept by hand from before the OPENING model (its latest row MANUAL, no SMS).
  const kappa = () => goldenRow("account_balances", 19);
  const kappaOpening = (ms = 0) => up("account_balances", { ...kappa(), id: 605, sourceType: "OPENING", balance: "300.40", timestamp: "2026-11-08T09:59:59.999999999" }, ms, uuid(6));

  it("ensureManualOpening during a transaction on the account: not set by hand", async () => {
    await push([kappaOpening(), up("account_balances", { ...kappa(), balance: "200.40", timestamp: "2026-11-30T09:00:00" }), newTx(1, "Kappa Bank", "4321", "EUR", false)]);
    expect(await summary()).toEqual(["transactions/added"]);
  });

  it("…during Update balance: set by hand, and taken off when the transaction comes in the next batch", async () => {
    await push([kappaOpening(), up("account_balances", { ...kappa(), balance: "250", timestamp: "2026-11-30T09:00:00" })], 0);
    const [e] = await balances();
    expect(e).toMatchObject({ label: "Kappa Bank 4321", info: { fields: { balance: ["200.40", "250"] }, guessed: true } });
    await push([newTx(1, "Kappa Bank", "4321", "EUR", false, 1)], 1_000);
    expect(await summary()).toEqual(["transactions/added"]);
  });
});
