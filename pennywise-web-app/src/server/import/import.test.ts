import { readFileSync } from "node:fs";
import { is, sql } from "drizzle-orm";
import { PgTable, getTableConfig } from "drizzle-orm/pg-core";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Db } from "../db";
import * as schema from "../db/schema";
import { addUser, testDb } from "../testing";
import { handleImport } from "./handler";
import { BackupError, parseBackup } from "./parse";
import { seedSyncId } from "../sync/tables";
import { CHUNK, getImportInfo, replaceSnapshot } from "./store";

const fixture = (v: string) => readFileSync(`fixtures/v${v}.json`, "utf8");
const backup = (database: object, extra: object = {}) => JSON.stringify({ _format: "PennyWise Backup v1.3", database, ...extra });
const row = { id: 1, amount: "5", merchantName: "M", category: "C", transactionType: "EXPENSE", dateTime: "2026-01-01T00:00:00", transactionHash: "h" };
const only = (over: object) => parseBackup(backup({ transactions: [{ ...row, ...over }] })).transactions[0];

describe("parseBackup", () => {
  it("fills the app's defaults for what an old backup lacks", () => {
    const b = parseBackup(fixture("1.0"));
    expect(b.transactions).toHaveLength(2);
    expect(b.transactions[0]).toMatchObject({ currency: "INR", isDeleted: false, excludedFromAnalytics: false, loanId: null, updatedAt: null });
    expect(b.categories[0]).toMatchObject({ displayOrder: 999, isSystem: false, parentId: null });
    const account = parseBackup(fixture("1.1")).balances[0];
    expect(account).toMatchObject({ includeInNetWorth: true, profileId: 1, isHidden: false, timestamp: "2026-03-10T09:30:00" });
  });

  it("leaves out bad, duplicate and orphan rows, and counts them", () => {
    expect(parseBackup(fixture("1.3")).counts.transactions).toEqual({ stored: 2, skipped: 5 });
    const b = parseBackup(fixture("1.2"));
    expect(b.counts.transaction_splits).toEqual({ stored: 1, skipped: 1 });
    expect(b.counts.transaction_tag_cross_refs).toEqual({ stored: 1, skipped: 1 });
  });

  it("keeps a loan share only when its transaction and loan are both there", () => {
    const loan = { id: 3, direction: "LENT", originalAmount: "40", remainingAmount: "40", status: "ACTIVE" };
    const share = { transactionId: 1, loanId: 3, amount: "40", createdAt: "2026-01-01T00:00:00" };
    const b = parseBackup(backup({
      transactions: [row], loans: [loan],
      loan_shares: [{ id: 1, ...share }, { id: 2, ...share, transactionId: 9 }, { id: 3, ...share, loanId: 9 }, { id: 1, ...share }, { id: 4, ...share, amount: "x" }],
    }));
    expect(b.loanShares).toEqual([{ id: 1, transactionId: 1, loanId: 3, amount: "40" }]);
    expect(b.counts.loan_shares).toEqual({ stored: 1, skipped: 4 });
  });

  it("reads null or an unknown value as the default where the app does", () => {
    expect(parseBackup(fixture("1.3")).transactions[0]).toMatchObject({ isDeleted: false, budgetImpactType: null });
    expect(parseBackup(backup({ loans: [{ id: 1, direction: "LENT", originalAmount: "1", remainingAmount: "1", status: "ODD" }] })).loans[0]?.status).toBe("ACTIVE");
  });

  it("keeps every digit, and never rounds a time into the next day", () => {
    expect(parseBackup(fixture("1.3")).transactions[0]).toMatchObject({ amount: "123456789012345678.123456789", dateTime: "2026-03-31T23:59:59.999999" });
    for (const bad of ["", "1e5", "NaN", "0x10", "1,000", " 5"]) expect(only({ amount: bad })).toBeUndefined();
    expect(only({ amount: "-41.50" })?.amount).toBe("-41.50");
  });

  it("keeps only the settings the figures need", () => {
    expect(parseBackup(fixture("1.3")).settings).toEqual({
      count_credit_as_expense: true, budget_cycle_start_day: 25, selected_profile_id: 1, display_currency: "INR", ignored_accounts: ["Example Bank_9999"],
    });
  });

  it("removes characters the database can't hold", () => {
    expect(only({ merchantName: "a\0b\ud800" })?.merchantName).toBe("ab�");
  });

  it("refuses other files without quoting them", () => {
    for (const bad of ["", "secret text", "[]", "null", "{}", '{"_format":"Other"}', '{"_format":"PennyWise Backup v2.0","database":{}}',
      '{"_format":"PennyWise Backup v10","database":{}}', '{"_format":"PennyWise Backup v1.3"}', backup({ transactions: {} })]) {
      expect(() => parseBackup(bad)).toThrow(BackupError);
      try { parseBackup(bad); } catch (e) { expect(String(e)).not.toContain("secret"); }
    }
  });
});

describe("importing", () => {
  const A = "user-a";
  let db: Db;
  let logged: string[];
  beforeEach(async () => {
    db = await testDb();
    await addUser(db, A);
    logged = [];
    for (const m of ["log", "info", "warn", "error", "debug"] as const) vi.spyOn(console, m).mockImplementation((...a) => void logged.push(a.map(String).join(" ")));
  });
  afterEach(() => vi.restoreAllMocks());

  const request = (body: string | Uint8Array<ArrayBuffer> | null, method = "POST", headers: Record<string, string> = { "x-pennywise": "1" }) =>
    new Request("http://localhost/api/import", { method, body, headers });
  const upload = (body: string | Uint8Array<ArrayBuffer>, max?: number) => handleImport(request(body), db, A, max);
  const tables = Object.values(schema).filter((t) => is(t, PgTable)).map((t) => getTableConfig(t as PgTable).name);
  async function dump(skip: string[] = []) {
    const out: Record<string, unknown> = {};
    for (const name of tables.filter((t) => !skip.includes(t))) {
      const r = (await db.execute(sql`select * from ${sql.identifier(name)} order by 1`)) as unknown as { rows: unknown[] };
      out[name] = r.rows;
    }
    return JSON.stringify(out);
  }
  const ids = async () => (await db.select().from(schema.transactions)).map((t) => t.sourceId).sort();

  it.each(["1.0", "1.1", "1.2", "1.3"])("loads a v%s backup", async (v) => {
    expect((await upload(fixture(v))).status).toBe(200);
    const info = await getImportInfo(db, A);
    expect(info).toMatchObject({ format: `PennyWise Backup v${v}`, appVersion: "2.0.0", databaseVersion: 40, backupCreated: "2026-03-31T21:05:07.123456" });
    expect(await db.select().from(schema.transactions)).toHaveLength(info!.counts.transactions!.stored);
  });

  it("reads exact amounts and times back from the database", async () => {
    await upload(fixture("1.3"));
    const t = (await db.select().from(schema.transactions)).find((r) => r.sourceId === 1)!;
    expect(t.amount).toBe("123456789012345678.123456789");
    expect(t.dateTime).toBe("2026-03-31 23:59:59.999999");
  });

  it("stores loan shares, and the next import replaces them", async () => {
    const loan = { id: 3, direction: "LENT", originalAmount: "40", remainingAmount: "40", status: "ACTIVE" };
    await upload(backup({ transactions: [row], loans: [loan], loan_shares: [{ id: 5, transactionId: 1, loanId: 3, amount: "12.50" }] }));
    expect(await db.select().from(schema.loanShares)).toEqual([{ userId: A, sourceId: 5, transactionId: 1, loanId: 3, amount: "12.50" }]);
    expect((await getImportInfo(db, A))!.counts.loan_shares).toEqual({ stored: 1, skipped: 0 });
    await upload(backup({ transactions: [row] }));
    expect(await db.select().from(schema.loanShares)).toEqual([]);
  });

  it("takes a backup with money back links (upstream #1745): totals for the pages, links for phones", async () => {
    const refund = { ...row, id: 2, transactionType: "INCOME", transactionHash: "h2", refundLinkedTotal: "2" };
    const link = { id: 1, purchaseId: 1, refundId: 2, amount: "2", createdAt: "2026-01-02T00:00:00" };
    expect((await upload(backup({ transactions: [{ ...row, refundedTotal: "2" }, refund], refund_links: [link] }))).status).toBe(200);
    const pages = (await db.select().from(schema.transactions)).sort((x, y) => x.sourceId - y.sourceId);
    // The pages keep each side's total, so their figures take money back off as the phone does.
    expect(pages.map((t) => [t.refundedTotal, t.refundLinkedTotal])).toEqual([["2", null], [null, "2"]]);
    const synced = await db.select().from(schema.syncRows);
    const stored = synced.find((r) => r.tbl === "refund_links");
    expect(stored?.data).toMatchObject(link);
    expect(synced.find((r) => r.tbl === "transactions" && (r.data as { id: number }).id === 1)?.data).toMatchObject({ refundedTotal: "2" });
  });

  it("takes a backup with split groups and bills others paid, and seeds them for phones with the phone's keys", async () => {
    const loan = { id: 3, direction: "BORROWED", originalAmount: "40", remainingAmount: "40", status: "ACTIVE" };
    const split = {
      people_groups: [{ id: 1, uid: "g-1", name: "Example flat", createdAt: "2026-01-02T00:00:00", updatedAt: "2026-01-02T00:00:00" }],
      people_group_members: [{ groupId: 1, personId: 1 }],
      people_group_bills: [{ transactionId: 1, groupId: 1 }],
      borrowed_bills: [{ transactionId: 1, loanId: 3, amount: "5", billTotal: "15" }],
    };
    expect((await upload(backup({ transactions: [row], loans: [loan], ...split }))).status).toBe(200);
    expect(await db.select().from(schema.transactions)).toHaveLength(1);
    expect(await db.select().from(schema.loans)).toHaveLength(1);
    const synced = await db.select().from(schema.syncRows);
    const id = (tbl: string) => synced.find((r) => r.tbl === tbl)?.syncId;
    expect(id("people_groups")).toBe(seedSyncId("people_groups", "1"));
    expect(id("people_group_members")).toBe(seedSyncId("people_group_members", "1:1"));
    expect(id("people_group_bills")).toBe(seedSyncId("people_group_bills", "1"));
    expect(id("borrowed_bills")).toBe(seedSyncId("borrowed_bills", "1"));
    expect(synced.find((r) => r.tbl === "borrowed_bills")?.data).toMatchObject(split.borrowed_bills[0]!);
  });

  it("replaces the previous import", async () => {
    await upload(backup({ transactions: [row, { ...row, id: 2 }] }));
    await upload(backup({ transactions: [{ ...row, id: 7 }] }));
    expect(await ids()).toEqual([7]);
    expect(await db.select().from(schema.importInfo)).toHaveLength(1);
  });

  it("changes nothing when the file is refused", async () => {
    await upload(fixture("1.2"));
    const before = await dump();
    const cut = fixture("1.3");
    for (const [body, status] of [["junk", 422], [cut.slice(0, cut.length / 2), 422], [new Uint8Array([0xff, 0xfe, 0x00]), 422], [new Uint8Array([0x7b, 0xc3]), 422]] as const) {
      expect((await upload(body)).status).toBe(status);
    }
    expect((await upload(fixture("1.3"), 100)).status).toBe(413);
    expect(await dump()).toBe(before);
  });

  it("changes nothing when the database fails partway, and logs no data", async () => {
    await upload(fixture("1.2"));
    const before = await dump();
    const b = parseBackup(backup({ transactions: [row], loans: [{ id: 1, direction: "LENT", originalAmount: "1", remainingAmount: "1" }] }));
    b.loans[0]!.remainingAmount = "SECRET-not-a-number"; // loans go in last
    await expect(replaceSnapshot(db, A, b)).rejects.toThrow();
    expect(await dump()).toBe(before);

    await db.execute(sql`alter table loans add constraint boom check (currency <> 'SECRET')`);
    const res = await upload(backup({ transactions: [row], loans: [{ id: 1, direction: "LENT", originalAmount: "1", remainingAmount: "1", currency: "SECRET", status: "ACTIVE" }] }));
    expect(res.status).toBe(500);
    expect(await res.text()).not.toContain("SECRET");
    expect(await dump()).toBe(before);
    expect(logged).toEqual(["import failed 23514"]);
  });

  it("stores and logs nothing from the fields it must not keep", async () => {
    const M = "FORBIDDEN-MARKER";
    const body = backup({
      transactions: [{ ...row, smsBody: M, smsSender: M, receiptPath: M, rewardTierId: M, rewardChannel: M }, { ...row, id: 2, amount: M }],
      account_balances: [{ id: 1, bankName: "B", accountLast4: "1", balance: "1", timestamp: "2026-01-01T00:00:00", smsSource: M }],
      cards: [{ id: 1, cardLast4: "1", cardType: "DEBIT", bankName: "B", lastBalanceSource: M, customRewardProgram: M }],
      loans: [{ id: 1, direction: "LENT", originalAmount: "1", remainingAmount: "1", status: "ACTIVE", personName: M, note: M }],
      loan_shares: [{ id: 1, transactionId: 1, loanId: 1, amount: "1", personName: M, note: M }],
      exchange_rates: [{ id: 1, fromCurrency: "USD", toCurrency: "INR", rate: "1", updatedAt: "2026-01-01T00:00:00", provider: M }],
      ...Object.fromEntries(["unrecognized_sms", "bank_notifications", "chat_messages", "rules", "rule_applications", "merchant_mappings", "subscriptions", "people", "goals", "budgets", "loan_events", "reward_hints", M].map((k) => [k, [{ id: 1, body: M }]])),
    }, {
      metadata: { device: M, export_id: M }, receipts: [{ path: M, data_base64: M }], webhooks: [{ url: M }], [M]: M,
      preferences: {
        developer: { system_prompt: M }, sms: { x: M },
        app: { upi_id: M, taught_templates: [{ text: M }], bank_account_merges: { [M]: M }, ignored_accounts: [] },
        settings: { learned_senders: { [M]: M }, tracked_notification_apps: [M], strings: { user_name: M, system_prompt: M }, string_sets: { x: [M] } },
      },
    });
    expect((await upload(body)).status).toBe(200);
    // The pages' tables keep only what the pages show.
    const stored = await dump(["sync_rows"]);
    expect(stored).toContain('"merchant_name":"M"');
    expect(stored).not.toContain(M);
    expect(logged.join("\n")).not.toContain(M);
    // The sync rows keep synced tables' whole rows (a phone restores from them), but nothing
    // from the parts that never sync: chat, bank notifications, receipts, webhooks, metadata,
    // device-local preferences, or a table the app doesn't have.
    const synced = await db.select().from(schema.syncRows);
    expect(JSON.stringify(synced)).toContain(M);
    for (const r of synced) {
      expect(["chat_messages", "bank_notifications", M]).not.toContain(r.tbl);
      if (r.tbl === "preferences") expect(JSON.stringify(r.data)).not.toContain(M);
    }
    expect(synced.find((r) => r.tbl === "transactions" && (r.data as { id: number }).id === 1)?.data).toMatchObject({ smsBody: M });
  });

  it("needs a signed-in owner and the site's own header", async () => {
    for (const method of ["POST", "DELETE"]) {
      const body = method === "POST" ? fixture("1.0") : null;
      expect((await handleImport(request(body, method), db, null)).status).toBe(401);
      expect((await handleImport(request(body, method, {}), db, A)).status).toBe(403);
    }
    expect(await getImportInfo(db, A)).toBeNull();
  });

  it("deletes everything on request, but not the account", async () => {
    await upload(fixture("1.3"));
    expect((await handleImport(request(null, "DELETE"), db, A)).status).toBe(200);
    expect(await getImportInfo(db, A)).toBeNull();
    expect(await ids()).toEqual([]);
    expect(await db.select().from(schema.user)).toHaveLength(1);
  });

  it("inserts in batches PGlite takes: under 32,768 parameters for the widest table", () => {
    const widest = Math.max(...Object.values(schema).filter((t) => is(t, PgTable)).map((t) => getTableConfig(t as PgTable).columns.length));
    expect(CHUNK * widest).toBeLessThan(32_768);
  });

  it("takes a large backup", async () => {
    const transactions = Array.from({ length: 20_000 }, (_, i) => ({ ...row, id: i + 1, transactionHash: `h${i}` }));
    expect((await upload(backup({ transactions }))).status).toBe(200);
    expect(await db.select().from(schema.transactions)).toHaveLength(20_000);
  });

  it("gives two uploads at once one whole result", async () => {
    const r = await Promise.all([upload(backup({ transactions: [row] })), upload(backup({ transactions: [{ ...row, id: 9 }] }))]);
    expect(r.map((x) => x.status)).toEqual([200, 200]);
    expect(await ids()).toHaveLength(1);
  });
});
