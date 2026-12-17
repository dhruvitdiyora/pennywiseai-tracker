import { randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { and, eq, sql } from "drizzle-orm";
import { getTableConfig } from "drizzle-orm/pg-core";
import { beforeEach, describe, expect, it } from "vitest";
import type { SignedIn } from "../auth";
import type { Db } from "../db";
import * as s from "../db/schema";
import { handleImport } from "../import/handler";
import { SNAPSHOT, getImportInfo, replaceSnapshot } from "../import/store";
import { accountsView } from "../queries/accounts";
import { analyticsView } from "../queries/analytics";
import { homeView } from "../queries/home";
import { transactionList } from "../queries/transactions";
import { addUser, goldenBackup, testDb } from "../testing";
import { deleteUser } from "../users";
import { RateLimiter, clientIp, handleCreateCode, handlePair, handlePull, handlePush, handleRevokeDevice, handleStatus } from "./api";
import { CODE_ALPHABET, MAX_ACTIVE_CODES, MAX_DEVICES, createPairCode, listDevices } from "./devices";
import { type Change, FakePhone, backupChanges } from "./fake-phone";
import { MAX_CHANGES, wins } from "./sync";
import { MAX_ROW_BYTES, SEED_NAMESPACE, SYNC_TABLES, localKey, seedSyncId, uuidV5 } from "./tables";

const A = "user-a", B = "user-b";
const golden = () => JSON.parse(readFileSync("fixtures/golden/backup.json", "utf8")) as { _created: string; database: Record<string, Record<string, unknown>[]> };
const as = (id: string): SignedIn => ({ id, name: id, email: `${id}@example.test`, role: "member" });
const siteReq = (method: string, body?: object, headers: Record<string, string> = { "x-pennywise": "1" }) =>
  new Request("http://localhost/api/x", { method, body: body && JSON.stringify(body), headers: { "Content-Type": "application/json", ...headers } });

const T0 = 1_796_000_000_000; // a fixed "now", in ms
const tx = (id: number, extra: Record<string, unknown> = {}) => ({
  id, amount: "12.50", merchantName: `Shop ${id}`, category: "Food", transactionType: "EXPENSE", dateTime: "2026-11-20T10:00:00",
  transactionHash: `h${id}`, currency: "EUR", ...extra,
});
const up = (tbl: string, syncId: string, changedAt: number, data: Record<string, unknown>): Change => ({ tbl, syncId, op: "upsert", changedAt, data });
const del = (tbl: string, syncId: string, changedAt: number): Change => ({ tbl, syncId, op: "delete", changedAt });
const results = (body: Record<string, unknown>) => body.results as { syncId: string; status: string; reason?: string }[];

async function row(db: Db, userId: string, tbl: string, syncId: string) {
  return (await db.select().from(s.syncRows).where(and(eq(s.syncRows.userId, userId), eq(s.syncRows.tbl, tbl), eq(s.syncRows.syncId, syncId))))[0];
}
const conflicts = (db: Db, userId: string) => db.select().from(s.syncConflicts).where(eq(s.syncConflicts.userId, userId)).orderBy(s.syncConflicts.id);

/** Every row of the pages' tables a user owns (import_info's own columns left out), in a stable order. */
async function pageRows(db: Db, userId: string) {
  const out: Record<string, unknown> = {};
  for (const [table, owner] of SNAPSHOT) {
    const name = getTableConfig(table).name;
    if (name === "import_info") continue;
    const rows = (await db.execute(sql`select * from ${sql.identifier(name)} where ${owner} = ${userId}`) as unknown as { rows: Record<string, unknown>[] }).rows;
    out[name] = rows.map((r) => { delete r.user_id; return JSON.stringify(r); }).sort();
  }
  return out;
}

/** A view without whose it is and when it was loaded: everything else must match. */
function same(v: unknown): unknown {
  return JSON.parse(JSON.stringify(v, (k, x: unknown) =>
    k === "importedAt" || k === "userId" ? undefined : x instanceof Map ? { map: [...x] } : x instanceof Set ? { set: [...x] } : x));
}

let db: Db;
beforeEach(async () => {
  db = await testDb();
  await addUser(db, A);
  await addUser(db, B);
});

describe("ids", () => {
  it("makes RFC 9562 v5 UUIDs", () => {
    // The RFC's own example: "www.example.com" in the DNS namespace.
    expect(uuidV5("6ba7b810-9dad-11d1-80b4-00c04fd430c8", "www.example.com")).toBe("2ed6657d-e927-568b-95e1-2665a8aea6a2");
    expect(seedSyncId("transactions", "1")).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-5[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    expect(seedSyncId("transactions", "1")).not.toBe(seedSyncId("categories", "1"));
    // docs/sync-protocol.md names this one.
    expect(seedSyncId("preferences", "settings")).toBe("9b870277-b289-5ddb-996f-505968dd296c");
  });

  it("syncs every backup table but the excluded ones", () => {
    const tables = Object.keys(golden().database);
    for (const t of ["chat_messages", "bank_notifications"]) expect(SYNC_TABLES).not.toContain(t);
    for (const t of tables.filter((t) => !["chat_messages", "bank_notifications"].includes(t))) expect(SYNC_TABLES).toContain(t);
  });

  it("syncs money back links (upstream #1745), newer than the golden backup", () => {
    expect(SYNC_TABLES).toContain("refund_links");
  });

  it("syncs split groups and bills others paid, with the phone's keys", () => {
    for (const t of ["people_groups", "people_group_members", "people_group_bills", "borrowed_bills"] as const) expect(SYNC_TABLES).toContain(t);
    expect(localKey("people_groups", { id: 4 })).toBe("4");
    expect(localKey("people_group_members", { groupId: 4, personId: 9 })).toBe("4:9");
    expect(localKey("people_group_bills", { transactionId: 12, groupId: 4 })).toBe("12");
    expect(localKey("borrowed_bills", { transactionId: 12, loanId: 3 })).toBe("12");
    // The phone (SyncIds.seed) gives a member the same id.
    expect(seedSyncId("people_group_members", "4:9")).toBe(uuidV5(SEED_NAMESPACE, "people_group_members:4:9"));
  });
});

describe("pairing", () => {
  it("pairs with a good code, once", async () => {
    const { code, expiresAt } = await createPairCode(db, A, new Date(T0));
    expect(code).toHaveLength(8);
    for (const ch of code) expect(CODE_ALPHABET).toContain(ch);
    expect(expiresAt.getTime()).toBe(T0 + 10 * 60_000);
    const phone = new FakePhone(db, "Pixel");
    const r = await phone.pair(code.toLowerCase().replace(/(.{4})/, "$1-"), new Date(T0 + 60_000)); // typed loosely
    expect(r.status).toBe(200);
    expect(phone.token).toMatch(/^pws_[A-Za-z0-9_-]{43}$/);
    // The token is stored hashed only.
    const [d] = await db.select().from(s.syncDevices);
    expect(d!.name).toBe("Pixel");
    expect(d!.tokenHash).not.toContain(phone.token.slice(4));
    expect(JSON.stringify(await db.select().from(s.syncPairCodes))).not.toContain(code);
    // Used: a second phone can't.
    const again = await new FakePhone(db).pair(code, new Date(T0 + 61_000));
    expect(again).toEqual({ status: 400, body: { error: "code_invalid", message: expect.any(String) } });
  });

  it("answers an expired code and a wrong one the same way", async () => {
    const { code } = await createPairCode(db, A, new Date(T0));
    const expired = await new FakePhone(db).pair(code, new Date(T0 + 10 * 60_000 + 1));
    const wrong = await new FakePhone(db).pair("ABCDEFGH", new Date(T0));
    const garbage = await new FakePhone(db).pair("not a code", new Date(T0));
    expect(expired).toEqual(wrong);
    expect(garbage).toEqual(wrong);
    expect(wrong.status).toBe(400);
    expect(await db.select().from(s.syncDevices)).toEqual([]);
  });

  it("rate-limits pairing by address", async () => {
    const limiter = new RateLimiter(10, 15 * 60_000);
    const phone = new FakePhone(db);
    for (let i = 0; i < 10; i++) expect((await phone.pair("ABCDEFGH", new Date(T0 + i), limiter, "198.51.100.1")).status).toBe(400);
    const { code } = await createPairCode(db, A, new Date(T0));
    const blocked = await phone.pair(code, new Date(T0 + 20), limiter, "198.51.100.1");
    expect(blocked.status).toBe(429);
    expect(blocked.body.error).toBe("rate_limited");
    // Another address still can; the first can again once the window has passed.
    expect((await new FakePhone(db).pair(code, new Date(T0 + 30), limiter, "198.51.100.2")).status).toBe(200);
    expect((await phone.pair("ABCDEFGH", new Date(T0 + 15 * 60_000 + 1), limiter, "198.51.100.1")).status).toBe(400);
  });

  it("reads the address the proxy saw", () => {
    const r = (h: Record<string, string>) => new Request("http://localhost/", { headers: h });
    expect(clientIp(r({ "X-Forwarded-For": "1.1.1.1, 198.51.100.9" }))).toBe("198.51.100.9");
    expect(clientIp(r({ "X-Real-IP": "198.51.100.3" }))).toBe("198.51.100.3");
    expect(clientIp(r({}))).toBe("unknown");
  });

  it("keeps a few codes working at most, and caps the phones", async () => {
    const codes = [];
    for (let i = 0; i < MAX_ACTIVE_CODES + 1; i++) codes.push((await createPairCode(db, A, new Date(T0 + i))).code);
    expect((await new FakePhone(db).pair(codes[0]!, new Date(T0 + 10))).status).toBe(400); // the oldest stopped working
    expect((await new FakePhone(db).pair(codes[MAX_ACTIVE_CODES]!, new Date(T0 + 10))).status).toBe(200);
    // With a phone signed in, a pairing without a phone key (an older app) is refused, and the code stays unused.
    const { code } = await createPairCode(db, A);
    expect((await new FakePhone(db).pair(code)).body.error).toBe("too_many_devices");
    for (let i = 1; i < MAX_DEVICES; i++) await FakePhone.fromBefore(db, A);
    expect((await new FakePhone(db).pair(code)).body.error).toBe("too_many_devices");
  });

  it("refuses bad pairing bodies", async () => {
    const res = await handlePair(new Request("http://localhost/api/sync/pair", { method: "POST", body: "[]" }), db, new RateLimiter(100, 1000));
    expect(res.status).toBe(400);
  });

  it("makes codes and unpairs from the site, for the signed-in user only", async () => {
    expect((await handleCreateCode(siteReq("POST"), db, null)).status).toBe(401);
    expect((await handleCreateCode(siteReq("POST", {}, {}), db, as(A))).status).toBe(403);
    const made = await handleCreateCode(siteReq("POST"), db, as(A));
    const { code, url } = (await made.json()) as { code: string; url: string };
    expect(url).toMatch(/^https?:\/\//);
    const phone = new FakePhone(db);
    await phone.pair(code);
    expect((await listDevices(db, A)).map((d) => d.id)).toEqual([phone.deviceId]);
    // B can't unpair A's phone; signed out and without the header can't either.
    expect((await handleRevokeDevice(siteReq("DELETE"), db, as(B), phone.deviceId)).status).toBe(404);
    expect((await handleRevokeDevice(siteReq("DELETE"), db, null, phone.deviceId)).status).toBe(401);
    expect((await handleRevokeDevice(siteReq("DELETE", undefined, {}), db, as(A), phone.deviceId)).status).toBe(403);
    expect((await phone.status()).status).toBe(200);
    expect((await handleRevokeDevice(siteReq("DELETE"), db, as(A), phone.deviceId)).status).toBe(200);
    // Revoked: every call is refused at once.
    expect((await phone.status()).status).toBe(401);
    expect((await phone.pullOnce()).status).toBe(401);
    expect((await phone.push([])).status).toBe(401);
    expect(await listDevices(db, A)).toEqual([]);
    expect((await handleRevokeDevice(siteReq("DELETE"), db, as(A), phone.deviceId)).status).toBe(404);
  });

  it("lets a phone unpair itself, and only itself", async () => {
    const phone = await FakePhone.paired(db, A);
    const other = await FakePhone.paired(db, A);
    expect(await phone.unpair()).toEqual({ status: 200, body: { ok: true } });
    expect((await phone.status()).status).toBe(401);
    expect((await phone.unpair()).status).toBe(401);
    expect((await other.status()).status).toBe(200);
    expect((await listDevices(db, A)).map((d) => d.id)).toEqual([other.deviceId]);
  });

  it("refuses calls without a good token", async () => {
    const call = (h: Record<string, string>) => [
      handlePush(new Request("http://localhost/api/sync/push", { method: "POST", headers: h, body: "{}" }), db),
      handlePull(new Request("http://localhost/api/sync/pull", { headers: h }), db),
      handleStatus(new Request("http://localhost/api/sync/status", { headers: h }), db),
    ];
    const headers: Record<string, string>[] = [{}, { Authorization: "Bearer nope" }, { Authorization: `Bearer pws_${"A".repeat(43)}` }, { Authorization: "Basic abc" }];
    for (const h of headers) {
      for (const res of await Promise.all(call(h))) {
        expect(res.status).toBe(401);
        expect(((await res.json()) as { error: string }).error).toBe("unauthorized");
      }
    }
  });
});

describe("push", () => {
  let phone: FakePhone;
  beforeEach(async () => { phone = await FakePhone.paired(db, A, "Phone A"); });

  it("applies changes and answers each", async () => {
    const id = randomUUID();
    const r = await phone.push([up("transactions", id.toUpperCase(), T0, tx(1))]);
    expect(r.status).toBe(200);
    expect(results(r.body)).toEqual([{ syncId: id, status: "applied" }]);
    expect(r.body.rev).toBeGreaterThan(0);
    const held = await row(db, A, "transactions", id);
    expect(held).toMatchObject({ deleted: false, changedAt: T0, deviceId: phone.deviceId, data: tx(1) });
  });

  it("is idempotent by batch id", async () => {
    const id = randomUUID();
    const first = await phone.push([up("transactions", id, T0, tx(1))], {}, "batch-1");
    const revAfter = (await row(db, A, "transactions", id))!.rev;
    // A retry, even with other content, gets the first answer and writes nothing.
    const retry = await phone.push([up("transactions", id, T0 + 5, tx(1, { amount: "99" }))], {}, "batch-1");
    expect(retry).toEqual(first);
    expect(await row(db, A, "transactions", id)).toMatchObject({ rev: revAfter, changedAt: T0 });
    // Another device's batch with the same id is its own batch.
    const other = await FakePhone.paired(db, A, "Phone B");
    expect(results((await other.push([up("transactions", id, T0 + 9, tx(1, { amount: "7" }))], {}, "batch-1")).body)[0]!.status).toBe("applied");
  });

  it("keeps the last write, by changedAt, then by device id", async () => {
    const id = randomUUID();
    const other = await FakePhone.paired(db, A, "Phone B");
    await phone.push([up("transactions", id, T0 + 100, tx(1, { amount: "1" }))]);
    // Older loses, whoever sends it.
    expect(results((await other.push([up("transactions", id, T0 + 50, tx(1, { amount: "2" }))])).body)[0]!.status).toBe("stale");
    expect((await row(db, A, "transactions", id))!.data!.amount).toBe("1");
    // A tie goes to the larger device id.
    const [hi, lo] = phone.deviceId > other.deviceId ? [phone, other] : [other, phone];
    const id2 = randomUUID();
    await hi.push([up("transactions", id2, T0, tx(2, { amount: "10" }))]);
    expect(results((await lo.push([up("transactions", id2, T0, tx(2, { amount: "20" }))])).body)[0]!.status).toBe("stale");
    const id3 = randomUUID();
    await lo.push([up("transactions", id3, T0, tx(3, { amount: "30" }))]);
    expect(results((await hi.push([up("transactions", id3, T0, tx(3, { amount: "40" }))])).body)[0]!.status).toBe("applied");
    expect((await row(db, A, "transactions", id3))!.data!.amount).toBe("40");
    // The rule itself: the web (null) is the smallest id.
    expect(wins({ changedAt: 1, deviceId: null }, { changedAt: 1, deviceId: "a" })).toBe(false);
    expect(wins({ changedAt: 1, deviceId: "a" }, { changedAt: 1, deviceId: null })).toBe(true);
  });

  it("logs the losing version", async () => {
    const other = await FakePhone.paired(db, A, "Phone B");
    const id = randomUUID();
    await phone.push([up("transactions", id, T0 + 100, tx(1, { amount: "1" }))]);
    // A stale change is logged...
    await other.push([up("transactions", id, T0 + 50, tx(1, { amount: "2" }))]);
    // ...and so is a version this phone overwrote without having pulled it.
    await other.push([up("transactions", id, T0 + 200, tx(1, { amount: "3" }))]);
    const logged = await conflicts(db, A);
    expect(logged.map((c) => [c.data?.amount, c.deviceId, c.changedAt])).toEqual([["2", other.deviceId, T0 + 50], ["1", phone.deviceId, T0 + 100]]);
    // Once it has pulled (the next pull confirms the cursor), overwriting what it saw is no conflict.
    await phone.pullAll();
    await phone.pullAll();
    await phone.push([up("transactions", id, T0 + 300, tx(1, { amount: "4" }))]);
    expect(await conflicts(db, A)).toHaveLength(2);
    expect(((await phone.status()).body as { conflicts: number }).conflicts).toBe(2);
  });

  it("doesn't log a late copy of what it holds", async () => {
    const id = randomUUID();
    await phone.push([up("transactions", id, T0 + 100, tx(1))]);
    expect(results((await phone.push([up("transactions", id, T0, tx(1))])).body)[0]!.status).toBe("stale");
    expect(await conflicts(db, A)).toEqual([]);
  });

  describe("seenRev, the cursor sent with a push", () => {
    const id = randomUUID();
    let other: FakePhone;
    const amounts = async () => (await conflicts(db, A)).map((c) => c.data?.amount);
    beforeEach(async () => {
      other = await FakePhone.paired(db, A, "Phone B");
      await other.push([up("transactions", id, T0, tx(1, { amount: "1" }))]);
      await phone.pullAll();
    });

    it("says what the phone had seen, before its next pull does", async () => {
      await phone.push([up("transactions", id, T0 + 1, tx(1, { amount: "2" }))], { seenRev: phone.since });
      expect(await amounts()).toEqual([]);
    });

    it("leaves a phone that doesn't send it as before", async () => {
      await phone.push([up("transactions", id, T0 + 1, tx(1, { amount: "2" }))]);
      expect(await amounts()).toEqual(["1"]);
    });

    it("still logs a version written after it, once, also between two phones", async () => {
      const seenRev = phone.since;
      await other.push([up("transactions", id, T0 + 1, tx(1, { amount: "2" }))], { seenRev: other.since });
      const mine = [up("transactions", id, T0 + 2, tx(1, { amount: "3" }))];
      const first = await phone.push(mine, { seenRev }, "crossing");
      expect(await amounts()).toEqual(["2"]);
      // The same batch again, now with a later cursor: the first answer, nothing logged.
      await phone.pullAll();
      expect(await phone.push(mine, { seenRev: phone.since }, "crossing")).toEqual(first);
      expect(await amounts()).toEqual(["2"]);
      // The other phone hasn't pulled that: its late edit replaces it and logs it.
      await other.push([up("transactions", id, T0 + 3, tx(1, { amount: "4" }))], { seenRev: other.since });
      expect(await amounts()).toEqual(["2", "3"]);
    });

    it("never counts for less than the device's last pull", async () => {
      await phone.pullAll();
      await phone.push([up("transactions", id, T0 + 1, tx(1, { amount: "2" }))], { seenRev: 0 });
      expect(await amounts()).toEqual([]);
    });

    it("is ignored when it can't be right, and the push still applies", async () => {
      const top = ((await phone.status()).body as { rev: number }).rev;
      for (const seenRev of [top + 1, -1, top + 0.5, String(top), null, true, 1e300]) {
        const row = randomUUID();
        await other.push([up("transactions", row, T0, tx(9, { amount: "1" }))]);
        // Past the latest rev by one after that push.
        const bad = seenRev === top + 1 ? ((await phone.status()).body as { rev: number }).rev + 1 : seenRev;
        const before = (await conflicts(db, A)).length;
        const r = await phone.push([up("transactions", row, T0 + 1, tx(9, { amount: "2" }))], { seenRev: bad });
        expect([r.status, results(r.body)[0]!.status], String(bad)).toEqual([200, "applied"]);
        expect(await conflicts(db, A), String(bad)).toHaveLength(before + 1);
      }
    });
  });

  it("drops conflicts after 30 days", async () => {
    const other = await FakePhone.paired(db, A, "Phone B");
    const id = randomUUID();
    await phone.push([up("transactions", id, T0 + 100, tx(1))]);
    await other.push([up("transactions", id, T0, tx(1, { amount: "2" }))], {}, randomUUID(), new Date(T0 + 1000));
    expect(await conflicts(db, A)).toHaveLength(1);
    await phone.push([], {}, randomUUID(), new Date(T0 + 1000 + 31 * 86_400_000));
    expect(await conflicts(db, A)).toHaveLength(0);
  });

  it("keeps deletes as tombstones, which win and lose by the same rule", async () => {
    const id = randomUUID();
    await phone.push([up("transactions", id, T0, tx(1))]);
    expect(results((await phone.push([del("transactions", id, T0 + 10)])).body)[0]!.status).toBe("applied");
    expect(await row(db, A, "transactions", id)).toMatchObject({ deleted: true, data: { ...tx(1), isDeleted: true, transactionHash: "DELETED_1_h1" }, changedAt: T0 + 10 });
    // Other tables' tombstones keep nothing.
    const cat = randomUUID();
    await phone.push([up("categories", cat, T0, { id: 3, name: "Food", color: "#4caf50" }), del("categories", cat, T0 + 1)]);
    expect(await row(db, A, "categories", cat)).toMatchObject({ deleted: true, data: null });
    // An older upsert can't bring it back; a newer one can.
    expect(results((await phone.push([up("transactions", id, T0 + 5, tx(1))])).body)[0]!.status).toBe("stale");
    expect(results((await phone.push([up("transactions", id, T0 + 20, tx(1))])).body)[0]!.status).toBe("applied");
    // Deleting a row the server never had leaves a tombstone, so a late upsert from elsewhere loses.
    const ghost = randomUUID();
    await phone.push([del("transactions", ghost, T0 + 50)]);
    const other = await FakePhone.paired(db, A, "Phone B");
    expect(results((await other.push([up("transactions", ghost, T0 + 40, tx(9))])).body)[0]!.status).toBe("stale");
  });

  it("rejects bad changes one by one, and keeps the good ones", async () => {
    const good = randomUUID();
    const r = await phone.push([
      up("chat_messages", randomUUID(), T0, { id: 1 }),
      up("webhook_endpoints", randomUUID(), T0, { id: 1 }),
      up("transactions", "not-a-uuid", T0, tx(1)),
      { tbl: "transactions", syncId: randomUUID(), op: "replace", changedAt: T0, data: tx(1) },
      up("transactions", randomUUID(), -1, tx(1)),
      { tbl: "transactions", syncId: randomUUID(), op: "upsert", changedAt: "yesterday", data: tx(1) },
      { tbl: "transactions", syncId: randomUUID(), op: "upsert", changedAt: T0 },
      up("transactions", randomUUID(), T0, { ...tx(1), transactionType: "GIFT" }),
      up("transactions", randomUUID(), T0, { ...tx(1), amount: "a lot" }),
      { tbl: "budgets", syncId: randomUUID(), op: "upsert", changedAt: T0, data: [1, 2] },
      up("budgets", randomUUID(), T0, { id: 1, note: "x".repeat(MAX_ROW_BYTES) }),
      up("transactions", good, T0, tx(1)),
      null,
    ]);
    expect(r.status).toBe(200);
    expect(results(r.body).map((x) => x.reason ?? x.status)).toEqual([
      "unknown_table", "unknown_table", "bad_sync_id", "bad_op", "bad_changed_at", "bad_changed_at", "missing_data",
      "invalid_row", "invalid_row", "invalid_row", "too_large", "applied", "unknown_table",
    ]);
    expect(await db.select({ id: s.syncRows.syncId }).from(s.syncRows).where(eq(s.syncRows.userId, A))).toEqual([{ id: good }]);
  });

  it("stores rows without NUL or broken text, and unknown tables' rows as they came", async () => {
    const id = randomUUID();
    const sms = randomUUID();
    await phone.push([
      up("transactions", id, T0, tx(1, { merchantName: "Sh\u0000op \ud800", extra: { "k\u0000": ["a\u0000"] } })),
      up("unrecognized_sms", sms, T0, { id: 4, sender: "EXAMPLE", body: "Made-up message text", nested: { deep: [1, { two: 2 }] } }),
    ]);
    expect((await row(db, A, "transactions", id))!.data).toMatchObject({ merchantName: "Shop �", extra: { k: ["a"] } });
    expect((await row(db, A, "unrecognized_sms", sms))!.data).toEqual({ id: 4, sender: "EXAMPLE", body: "Made-up message text", nested: { deep: [1, { two: 2 }] } });
  });

  it("keeps only the settings the site reads from a preferences row", async () => {
    const id = seedSyncId("preferences", "settings");
    await phone.push([up("preferences", id, T0, {
      settings: { booleans: { unified_currency_mode: true, secret_flag: true }, strings: { base_currency: "EUR", system_prompt: "x" } },
      theme: { is_dark_theme_enabled: true }, app: { ignored_accounts: ["Bank|1234"], upi_id: "someone@bank" },
    })]);
    expect((await row(db, A, "preferences", id))!.data).toEqual({
      settings: { booleans: { unified_currency_mode: true }, ints: {}, longs: {}, strings: { base_currency: "EUR" } }, app: { ignored_accounts: ["Bank|1234"] },
    });
    expect((await getImportInfo(db, A))!.settings).toMatchObject({ unified_currency_mode: true, base_currency: "EUR", ignored_accounts: ["Bank|1234"] });
  });

  it("treats a clock ahead of the server's as now", async () => {
    const id = randomUUID();
    await phone.push([up("transactions", id, T0 + 86_400_000, tx(1))], {}, randomUUID(), new Date(T0));
    expect((await row(db, A, "transactions", id))!.changedAt).toBe(T0);
  });

  it("holds to its limits", async () => {
    const many = Array.from({ length: MAX_CHANGES + 1 }, (_, i) => up("transactions", randomUUID(), T0, tx(i)));
    const r = await phone.push(many);
    expect(r).toMatchObject({ status: 413, body: { error: "too_many_changes" } });
    expect((await phone.push(many.slice(0, MAX_CHANGES))).status).toBe(200);
    // Over 8 MB of body: refused before it is read whole.
    const big = Array.from({ length: 200 }, () => up("budgets", randomUUID(), T0, { id: 1, note: "x".repeat(50_000) }));
    expect(await phone.push(big)).toMatchObject({ status: 413, body: { error: "too_large" } });
    expect((await phone.push(big, {}, "has spaces")).status).toBe(413);
    const res = await handlePush(new Request("http://localhost/api/sync/push", { method: "POST", headers: { Authorization: `Bearer ${phone.token}` }, body: "{nope" }), db);
    expect(res.status).toBe(400);
    expect((await phone.push([], {}, "has spaces")).body.error).toBe("bad_batch_id");
  });
});

describe("pull", () => {
  it("pages through changes in rev order, and the cursor moves past the phone's own", async () => {
    const phone = await FakePhone.paired(db, A, "Phone A");
    const other = await FakePhone.paired(db, A, "Phone B");
    const ids = Array.from({ length: 25 }, () => randomUUID());
    await phone.push(ids.map((id, i) => up("transactions", id, T0, tx(i))));
    // The phone's own changes aren't sent back to it, but its cursor moves on.
    const own = await phone.pullOnce();
    expect(own.body).toMatchObject({ changes: [], hasMore: false });
    expect(own.body.nextSince).toBe((await phone.status()).body.rev);
    // Another phone gets them, 10 at a time, oldest first.
    const pages = await other.pullAll(10);
    expect(pages).toEqual([10, 10, 5]);
    expect([...other.rows.keys()]).toEqual(ids.map((id) => `transactions/${id}`));
    // Then an edit and a delete come as two changes after the cursor.
    await phone.push([up("transactions", ids[3]!, T0 + 1, tx(3, { amount: "1" })), del("transactions", ids[4]!, T0 + 1)]);
    const next = await other.pullOnce();
    const changes = (next.body.changes as { op: string; syncId: string; data?: { amount: string }; deviceId: string; rev: number }[]);
    expect(changes.map((c) => [c.op, c.syncId, c.data?.amount, c.deviceId])).toEqual([["upsert", ids[3], "1", phone.deviceId], ["delete", ids[4], "12.50", phone.deviceId]]);
    // A transaction's delete keeps its row, marked as the phone's trash marks it (the site's Trash lists it).
    expect((changes[1] as unknown as { data: Record<string, unknown> }).data).toMatchObject({ id: 4, isDeleted: true, transactionHash: "DELETED_4_h4" });
    expect(changes[0]!.rev).toBeLessThan(changes[1]!.rev);
    // includeOwn gives a phone everything again, e.g. after it lost its data.
    expect(((await phone.pullOnce(1000, true, 0)).body.changes as unknown[]).length).toBe(25);
  });

  it("checks its parameters", async () => {
    const phone = await FakePhone.paired(db, A);
    await phone.push([up("transactions", randomUUID(), T0, tx(1))]);
    const q = (query: string) => handlePull(new Request(`http://localhost/api/sync/pull?${query}`, { headers: { Authorization: `Bearer ${phone.token}` } }), db);
    expect((await q("since=-1")).status).toBe(400);
    expect((await q("since=abc")).status).toBe(400);
    expect((await q("since=0&limit=x")).status).toBe(400);
    expect((await q("since=0&limit=0")).status).toBe(200); // clamped to 1
    const ahead = await q("since=999999999");
    expect(ahead.status).toBe(409);
    expect(((await ahead.json()) as { error: string }).error).toBe("cursor_ahead");
  });

  it("records what the phone has pulled", async () => {
    const phone = await FakePhone.paired(db, A);
    const other = await FakePhone.paired(db, A, "B");
    await other.push([up("transactions", randomUUID(), T0, tx(1))]);
    await phone.pullAll();
    await phone.pullAll(); // the second pull confirms the first one's cursor
    const st = (await phone.status()).body as { rev: number; device: { lastPullRev: number } };
    expect(st.device.lastPullRev).toBe(st.rev);
  });
});

describe("projection: the pages show synced data as an import of the same backup", () => {
  it("matches replaceSnapshot on the golden backup, figure for figure", async () => {
    await replaceSnapshot(db, B, goldenBackup());
    const phone = await FakePhone.paired(db, A);
    const root = golden();
    const answers = await phone.pushBackup(root, 25, T0, { clientTime: root._created, appVersion: "9.9.9" });
    expect(answers.length).toBeGreaterThan(3);
    for (const a of answers) expect(results(a.body).every((r) => r.status === "applied")).toBe(true);

    expect(await pageRows(db, A)).toEqual(await pageRows(db, B));
    const info = (await getImportInfo(db, A))!;
    const imported = (await getImportInfo(db, B))!;
    expect(info.settings).toEqual(imported.settings);
    expect(info.backupCreated).toBe(imported.backupCreated);
    expect(info.format).toBe("PennyWise Sync");
    for (const [k, c] of Object.entries(imported.counts)) expect(info.counts[k]?.stored, k).toBe(c.stored);
    for (const sp of [{}, { profile: "all" }, { period: "all" }]) {
      expect(same(await homeView(db, A, sp))).toEqual(same(await homeView(db, B, sp)));
      expect(same(await analyticsView(db, A, sp))).toEqual(same(await analyticsView(db, B, sp)));
      expect(same(await transactionList(db, A, sp))).toEqual(same(await transactionList(db, B, sp)));
    }
    expect(same(await accountsView(db, A))).toEqual(same(await accountsView(db, B)));
  });

  it("follows edits and deletes, dependent rows included", async () => {
    const phone = await FakePhone.paired(db, A);
    const t = randomUUID(), split = randomUUID(), alias = randomUUID();
    await phone.push([
      up("transaction_splits", split, T0, { id: 5, transactionId: 1, category: "Food", amount: "2" }), // before its transaction
      up("transactions", t, T0, tx(1)),
      up("merchant_aliases", alias, T0, { merchantName: "Shop 1", alias: "Corner shop" }),
    ]);
    const list = async () => (await transactionList(db, A, { period: "all" }))!.rows;
    expect((await list()).map((r) => [r.id, r.merchant])).toEqual([[1, "Corner shop"]]);
    expect(await db.select({ id: s.transactionSplits.sourceId }).from(s.transactionSplits).where(eq(s.transactionSplits.userId, A))).toEqual([{ id: 5 }]);
    // An edit shows (and the pages' cached copy is read again).
    await phone.push([up("transactions", t, T0 + 1, tx(1, { amount: "99.00" })), up("merchant_aliases", alias, T0 + 1, { merchantName: "Shop 2", alias: "Other" })]);
    const [r1] = await list();
    expect(r1!.merchant).toBe("Shop 1");
    expect(await db.select({ m: s.merchantAliases.merchantName }).from(s.merchantAliases).where(eq(s.merchantAliases.userId, A))).toEqual([{ m: "Shop 2" }]);
    expect((await db.select({ a: s.transactions.amount }).from(s.transactions).where(eq(s.transactions.userId, A)))[0]!.a).toBe("99.00");
    // Deleting the transaction takes its split off the pages too.
    await phone.push([del("transactions", t, T0 + 2)]);
    expect(await list()).toEqual([]);
    expect(await db.select().from(s.transactionSplits).where(eq(s.transactionSplits.userId, A))).toEqual([]);
    // Tables the pages don't show stay in sync_rows only.
    const goal = randomUUID();
    await phone.push([up("goals", goal, T0, { id: 1, name: "Bike" })]);
    expect((await row(db, A, "goals", goal))!.data).toEqual({ id: 1, name: "Bike" });
  });
});

describe("backup import and sync", () => {
  const upload = (userId: string, body: string, method = "POST") =>
    handleImport(new Request("http://localhost/api/import", { method, body: method === "POST" ? body : undefined, headers: { "x-pennywise": "1" } }), db, userId);
  const file = () => readFileSync("fixtures/golden/backup.json", "utf8");

  it("an import seeds the sync rows, and a phone's first sync meets them", async () => {
    expect((await upload(A, file())).status).toBe(200);
    const seeded = await db.select().from(s.syncRows).where(eq(s.syncRows.userId, A));
    const expected = backupChanges(golden(), 0);
    expect(seeded).toHaveLength(expected.length);
    expect(seeded.every((r) => r.changedAt === 0 && r.deviceId === null)).toBe(true);
    const pagesBefore = await pageRows(db, A);

    const phone = await FakePhone.paired(db, A);
    // Its first pull gets the import's rows...
    await phone.pullAll();
    expect(phone.rows.size).toBe(expected.length);
    // ...and pushing the same rows makes no copies, no new revs and no conflicts.
    const rev = (await phone.status()).body.rev;
    await phone.pushBackup(golden(), 100, T0);
    expect(await db.select().from(s.syncRows).where(eq(s.syncRows.userId, A))).toHaveLength(expected.length);
    expect((await phone.status()).body.rev).toBe(rev);
    expect(await conflicts(db, A)).toEqual([]);
    expect(await pageRows(db, A)).toEqual(pagesBefore);
    // A second phone starting from 0 still gets them all.
    const other = await FakePhone.paired(db, A, "Second");
    await other.pullAll();
    expect(other.rows.size).toBe(expected.length);
  });

  it("is refused while a phone is paired, and works again once it's unpaired", async () => {
    const phone = await FakePhone.paired(db, A);
    await phone.push([up("transactions", randomUUID(), T0, tx(1))]);
    for (const method of ["POST", "DELETE"]) {
      const res = await upload(A, file(), method);
      expect(res.status).toBe(409);
      expect(((await res.json()) as { error: string }).error).toBe("Sync is on; unpair your phone to import a file.");
    }
    expect(await db.select().from(s.syncRows).where(eq(s.syncRows.userId, A))).toHaveLength(1);
    // B has no phone: B's import works.
    expect((await upload(B, file())).status).toBe(200);
    await handleRevokeDevice(siteReq("DELETE"), db, as(A), phone.deviceId);
    expect((await upload(A, file())).status).toBe(200);
    expect(await db.select().from(s.syncRows).where(eq(s.syncRows.userId, A))).toHaveLength(backupChanges(golden(), 0).length);
    expect((await upload(A, "", "DELETE")).status).toBe(200);
    expect(await db.select().from(s.syncRows).where(eq(s.syncRows.userId, A))).toEqual([]);
  });
});

describe("user isolation", () => {
  it("a token reads and writes only its own user's rows", async () => {
    const a = await FakePhone.paired(db, A, "A's phone");
    const b = await FakePhone.paired(db, B, "B's phone");
    const shared = randomUUID(); // both phones happen to use one sync id
    await a.push([up("transactions", shared, T0, tx(1, { merchantName: "Alpha" }))]);
    await b.push([up("transactions", shared, T0 + 1, tx(1, { merchantName: "Bravo" })), up("goals", randomUUID(), T0, { id: 1 })]);
    expect((await row(db, A, "transactions", shared))!.data!.merchantName).toBe("Alpha");
    expect((await row(db, B, "transactions", shared))!.data!.merchantName).toBe("Bravo");
    expect(await conflicts(db, A)).toEqual([]);
    // Pull and status see only their own user.
    await a.pullAll(10, true);
    expect([...a.rows.values()].map((r) => r!.merchantName)).toEqual(["Alpha"]);
    const st = (await a.status()).body as { tables: Record<string, unknown>; device: { id: string } };
    expect(st.tables).toEqual({ transactions: { live: 1, deleted: 0 } });
    expect(st.device.id).toBe(a.deviceId);
    // The pages too.
    expect((await transactionList(db, A, { period: "all" }))!.rows.map((r) => r.merchant)).toEqual(["Alpha"]);
    // A's delete of that id is A's alone.
    await a.push([del("transactions", shared, T0 + 5)]);
    expect((await row(db, B, "transactions", shared))!.deleted).toBe(false);
    // A pairing code works only for the user who made it.
    const { code } = await createPairCode(db, B);
    await db.update(s.syncDevices).set({ revokedAt: new Date(T0) }).where(eq(s.syncDevices.id, b.deviceId)); // B's one phone signs out first
    const c = new FakePhone(db);
    await c.pair(code);
    expect((await db.select().from(s.syncDevices).where(eq(s.syncDevices.id, c.deviceId)))[0]!.userId).toBe(B);
  });

  it("deleting a user takes their phones, codes, sync rows, conflicts and batches", async () => {
    const a = await FakePhone.paired(db, A);
    const a2 = await FakePhone.paired(db, A, "Second");
    const b = await FakePhone.paired(db, B);
    const id = randomUUID();
    await a.push([up("transactions", id, T0 + 10, tx(1))]);
    await a2.push([up("transactions", id, T0, tx(1, { amount: "2" }))]);
    await createPairCode(db, A);
    await b.push([up("transactions", randomUUID(), T0, tx(1))]);
    expect(await conflicts(db, A)).toHaveLength(1);
    await addUser(db, "admin-x", "admin");
    expect(await deleteUser(db, "admin-x", A)).toBe("deleted");
    for (const t of [s.syncRows, s.syncConflicts, s.syncDevices, s.syncPairCodes]) {
      expect(await db.select().from(t).where(eq(t.userId, A))).toEqual([]);
    }
    expect(await db.select().from(s.syncBatches).where(eq(s.syncBatches.deviceId, a.deviceId))).toEqual([]);
    expect((await a.status()).status).toBe(401);
    expect((await b.status()).status).toBe(200);
    expect(await db.select().from(s.syncRows).where(eq(s.syncRows.userId, B))).toHaveLength(1);
  });
});
