import { createHash, createSign, generateKeyPairSync, randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { PGlite } from "@electric-sql/pglite";
import { and, eq, isNull } from "drizzle-orm";
import { beforeEach, describe, expect, it } from "vitest";
import { createAuth } from "../auth";
import type { Db } from "../db";
import * as s from "../db/schema";
import { addUser, testDb } from "../testing";
import { activityList } from "./activity";
import { RateLimiter, handlePair, handlePull, handlePush, handleStatus } from "./api";
import { type Device, authDevice, createPairCode, plainHash, sampleOf } from "./devices";
import { type KeySource } from "./google-id-token";
import { type PasswordHasher, handleGoogleSignIn, handlePasswordSignIn } from "./sign-in";
import { DeviceGone, push } from "./sync";
import { entryText } from "@/components/activity-text";


// One phone per account (docs/sync-protocol.md, "One phone"). Made-up users, phones and keys only.
const T0 = 1_796_000_000_000;
const PASSWORD = "test-password-123";
const KEY_A = "phone-key-aaaaaaaaaaaa";
const KEY_B = "phone-key-bbbbbbbbbbbb";
const KEY_C = "phone-key-cccccccccccc";
const WEB_CLIENT = "test-web-client.apps.example.test";
const KID = "test-key-1";
const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
const testKeys: KeySource = async (kid) => (kid === KID ? publicKey : null);

let db: Db;
let hasher: PasswordHasher;
let ip = 0;
const noLimit = () => new RateLimiter(1_000_000, 60_000);
const at = (min: number) => new Date(T0 + min * 60_000);
const tx = (id: number, extra: Record<string, unknown> = {}) => ({
  id, amount: "12.50", merchantName: `Shop ${id}`, category: "Food", transactionType: "EXPENSE", dateTime: "2026-11-20T10:00:00",
  transactionHash: `h${id}`, currency: "EUR", ...extra,
});

type Body = Record<string, unknown>;
const post = (path: string, body: unknown, headers: Record<string, string> = {}) => new Request(`http://localhost${path}`, {
  method: "POST", headers: { "Content-Type": "application/json", "X-Forwarded-For": `198.51.100.${++ip % 250}`, ...headers }, body: JSON.stringify(body),
});
const read = async (r: Response) => ({ status: r.status, body: (await r.json()) as Body });

function signIn(body: Body, now = at(0), email = "owner@example.test") {
  return handlePasswordSignIn(post("/api/sync/sign-in", { email, password: PASSWORD, ...body }), db, { hasher, limiter: noLimit(), lockout: new RateLimiter(5, 15 * 60_000), now }).then(read);
}
function jwt(claims: Body) {
  const enc = (o: object) => Buffer.from(JSON.stringify(o)).toString("base64url");
  const head = enc({ alg: "RS256", kid: KID, typ: "JWT" });
  const b = enc(claims);
  return `${head}.${b}.${createSign("RSA-SHA256").update(`${head}.${b}`).sign(privateKey).toString("base64url")}`;
}
const idToken = () => jwt({ iss: "https://accounts.google.com", aud: WEB_CLIENT, sub: "1000001", email: "owner@example.test", email_verified: true,
  iat: Math.floor(T0 / 1000) - 10, exp: Math.floor(T0 / 1000) + 3600 });
function google(body: Body, now = at(0)) {
  return handleGoogleSignIn(post("/api/sync/sign-in/google", { idToken: idToken(), ...body }), db, { keys: testKeys, limiter: noLimit(), now }).then(read);
}
const pair = (body: Body, now = at(0)) => handlePair(post("/api/sync/pair", body), db, noLimit(), now).then(read);

const auth = (token: string, key?: string) => ({ Authorization: `Bearer ${token}`, ...(key ? { "X-Phone-Key": key } : {}) });
async function pushTx(token: string, id: number, now = at(1), key?: string) {
  const r = await handlePush(post("/api/sync/push", { batchId: randomUUID(), changes: [{ tbl: "transactions", syncId: randomUUID(), op: "upsert", changedAt: now.getTime(), data: tx(id) }] }, auth(token, key)), db, now);
  return read(r);
}
const pull = (token: string, now = at(2)) => handlePull(new Request("http://localhost/api/sync/pull?since=0", { headers: auth(token) }), db, now).then(read);
const active = (userId = "owner") => db.select().from(s.syncDevices).where(and(eq(s.syncDevices.userId, userId), isNull(s.syncDevices.revokedAt)));

beforeEach(async () => {
  process.env.BETTER_AUTH_SECRET = "test-secret-test-secret-test-secret-1234";
  process.env.GOOGLE_CLIENT_ID = WEB_CLIENT;
  process.env.GOOGLE_CLIENT_SECRET = "test-secret-not-real";
  db = await testDb();
  hasher = (await createAuth(db).$context).password;
  await db.insert(s.user).values({ id: "owner", name: "Owner", email: "owner@example.test" });
  await db.insert(s.account).values({ id: "acc-owner", accountId: "owner", providerId: "credential", userId: "owner", password: await hasher.hash(PASSWORD) });
});

/** Phone A signed in with its key and one transaction sent: the account's phone. */
async function phoneA() {
  const a = await signIn({ deviceName: "Pixel 9", phoneKey: KEY_A });
  expect(a.status).toBe(200);
  expect(a.body).toMatchObject({ lastPhone: false, firstPhone: true, accountEmpty: true, mode: "merge" });
  expect((await pushTx(a.body.token as string, 1)).status).toBe(200);
  return a.body.token as string;
}

describe("another phone signs in", () => {
  it("is told which phone, when it last synced and how many transactions, and nothing changes", async () => {
    const tokenA = await phoneA();
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, phoneTransactions: 3 }, at(5));
    expect(b.status).toBe(409);
    expect(b.body).toMatchObject({ error: "phone_in_use", phone: { name: "Pixel 9", lastSyncedAt: at(1).toISOString() }, others: 1,
      accountTransactions: 1, mode: "replace", lastPhone: false, accountEmpty: false });
    expect(b.body.token).toBeUndefined();
    expect(await active()).toHaveLength(1);
    expect((await pushTx(tokenA, 2, at(6))).status).toBe(200);
  });

  it("takes over with takeOver: the old phone gets 401 replaced naming the new one, and the log says so", async () => {
    const tokenA = await phoneA();
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, takeOver: true, phoneTransactions: 3 }, at(5));
    expect(b.status).toBe(200);
    expect(b.body).toMatchObject({ mode: "replace", lastPhone: false, replaced: ["Pixel 9"], accountTransactions: 1 });
    const pushed = await pushTx(tokenA, 2, at(6));
    expect(pushed).toMatchObject({ status: 401, body: { error: "replaced", by: "Pixel 10" } });
    expect((await pull(tokenA)).body).toMatchObject({ error: "replaced", by: "Pixel 10" });
    const [d] = await active();
    expect(d!.name).toBe("Pixel 10");
    const old = (await db.select().from(s.syncDevices).where(eq(s.syncDevices.name, "Pixel 9")))[0]!;
    expect(old).toMatchObject({ revokedReason: "replaced", revokedBy: d!.id });
    const log = await activityList(db, "owner");
    const line = log.entries.find((e) => e.action === "took_over")!;
    expect(entryText(false, line).title).toBe("Pixel 10 took over from Pixel 9");
    expect(line.undo).toBe("none");
    expect(line.reason).toMatch(/can't be undone/);
  });

  it("works the same through Google", async () => {
    await phoneA();
    expect((await google({ deviceName: "Pixel 10", phoneKey: KEY_B })).body).toMatchObject({ error: "phone_in_use" });
    const g = await google({ deviceName: "Pixel 10", phoneKey: KEY_B, takeOver: true });
    expect(g).toMatchObject({ status: 200, body: { mode: "replace", replaced: ["Pixel 9"] } });
    expect((await active()).map((d) => d.signInMethod)).toEqual(["google"]);
  });

  it("through a pairing code: the refusal leaves the code unused for the takeover", async () => {
    await phoneA();
    const { code } = await createPairCode(db, "owner", at(3));
    const first = await pair({ code, deviceName: "Pixel 10", phoneKey: KEY_B }, at(4));
    expect(first).toMatchObject({ status: 409, body: { error: "phone_in_use", phone: { name: "Pixel 9" } } });
    const again = await pair({ code, deviceName: "Pixel 10", phoneKey: KEY_B, takeOver: true }, at(5));
    expect(again).toMatchObject({ status: 200, body: { mode: "replace", replaced: ["Pixel 9"] } });
    expect((await pair({ code, deviceName: "Pixel 11", phoneKey: KEY_C, takeOver: true }, at(6))).body).toMatchObject({ error: "code_invalid" });
  });

  it("says nothing about the account before the password is right", async () => {
    await phoneA();
    const wrong = await handlePasswordSignIn(post("/api/sync/sign-in", { email: "owner@example.test", password: "not-the-password", deviceName: "X", phoneKey: KEY_B, takeOver: true }), db,
      { hasher, limiter: noLimit(), lockout: new RateLimiter(5, 15 * 60_000), now: at(5) }).then(read);
    expect(wrong).toMatchObject({ status: 401, body: { error: "sign_in_failed" } });
    expect(JSON.stringify(wrong.body)).not.toContain("Pixel");
    expect(await active()).toHaveLength(1);
  });

  it("two phones taking over at once: one phone is left, and the other was told", async () => {
    await phoneA();
    const [b, c] = await Promise.all([
      signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, takeOver: true }, at(5)),
      signIn({ deviceName: "Pixel 11", phoneKey: KEY_C, takeOver: true }, at(5)),
    ]);
    expect([b.status, c.status]).toEqual([200, 200]);
    const left = await active();
    expect(left).toHaveLength(1);
    const loser = left[0]!.name === "Pixel 10" ? c : b;
    expect((await pushTx(loser.body.token as string, 9, at(6))).body).toMatchObject({ error: "replaced", by: left[0]!.name });
  });

  it("a push that checked its token before a takeover doesn't land", async () => {
    const tokenA = await phoneA();
    const dev = await authDevice(db, `Bearer ${tokenA}`, at(5));
    expect("id" in dev).toBe(true);
    await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, takeOver: true }, at(5));
    await expect(push(db, dev as Device, "late", [{ tbl: "transactions", syncId: randomUUID(), op: "upsert", changedAt: T0, data: tx(5) }], {}, at(6)))
      .rejects.toBeInstanceOf(DeviceGone);
    const rows = await db.select().from(s.syncRows).where(eq(s.syncRows.tbl, "transactions"));
    expect(rows).toHaveLength(1);
  });

  it("leaves another user's phone alone", async () => {
    await addUser(db, "other");
    await db.insert(s.account).values({ id: "acc-other", accountId: "other", providerId: "credential", userId: "other", password: await hasher.hash(PASSWORD) });
    const o = await signIn({ deviceName: "Other phone", phoneKey: KEY_C }, at(0), "other@example.test");
    expect(o.status).toBe(200);
    await phoneA();
    await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, takeOver: true }, at(5));
    expect((await active("other")).map((d) => d.name)).toEqual(["Other phone"]);
    expect((await pushTx(o.body.token as string, 3, at(6))).status).toBe(200);
  });
});

describe("the phone's own data", () => {
  it("a new phone with transactions, and no other phone signed in, is asked before its data is replaced", async () => {
    await phoneA();
    await db.update(s.syncDevices).set({ revokedAt: at(2), revokedReason: "unpaired" });
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, phoneTransactions: 4 }, at(5));
    expect(b).toMatchObject({ status: 409, body: { error: "replaces_phone_data", mode: "replace", accountTransactions: 1 } });
    expect(await active()).toHaveLength(0);
    // Without transactions of its own nothing is asked.
    expect((await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B }, at(6))).body).toMatchObject({ mode: "replace", replaced: [] });
  });

  it("the same phone again (it was the last) merges, with no question", async () => {
    await phoneA();
    await db.update(s.syncDevices).set({ revokedAt: at(2), revokedReason: "unpaired" });
    const again = await signIn({ deviceName: "Pixel 9", phoneKey: KEY_A, phoneTransactions: 10 }, at(5));
    expect(again).toMatchObject({ status: 200, body: { lastPhone: true, mode: "merge" } });
  });

  it("the same phone signing in while its old device still works replaces that device without asking", async () => {
    await phoneA();
    const again = await signIn({ deviceName: "Pixel 9", phoneKey: KEY_A, phoneTransactions: 10 }, at(5));
    expect(again).toMatchObject({ status: 200, body: { lastPhone: true, mode: "merge", replaced: [] } });
    expect(await active()).toHaveLength(1);
    expect((await activityList(db, "owner")).entries.some((e) => e.action === "took_over")).toBe(false);
  });

  it("A → B → A: once B has sent something, A is a new phone again", async () => {
    await phoneA();
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, takeOver: true }, at(5));
    // B never sent anything: A is still the account's last phone.
    const a1 = await signIn({ deviceName: "Pixel 9", phoneKey: KEY_A, phoneTransactions: 2 }, at(6));
    expect(a1.body).toMatchObject({ error: "phone_in_use", lastPhone: true, mode: "merge" });
    expect((await pushTx(b.body.token as string, 7, at(7))).status).toBe(200);
    const a2 = await signIn({ deviceName: "Pixel 9", phoneKey: KEY_A, phoneTransactions: 2 }, at(8));
    expect(a2.body).toMatchObject({ error: "phone_in_use", phone: { name: "Pixel 10" }, lastPhone: false, mode: "replace", accountTransactions: 2 });
    expect((await signIn({ deviceName: "Pixel 9", phoneKey: KEY_A, takeOver: true }, at(9))).body).toMatchObject({ replaced: ["Pixel 10"] });
  });

  /** An import, as it seeds the account: rows with no device and changedAt 0, ids 1…n, hashes from [hashOf]. */
  const seedImport = (ids: number[], hashOf = (id: number) => `h${id}`) =>
    db.insert(s.syncRows).values(ids.map((id) => ({ userId: "owner", tbl: "transactions", syncId: randomUUID(), data: tx(id, { transactionHash: hashOf(id) }), changedAt: 0, rev: id })));
  /** What the phone sends: its transactions' ids and the sha256 of their hashes without delete/merge prefixes. */
  const sample = (rows: [number, string][]) => rows.map(([id, hash]) => ({ id, h: createHash("sha256").update(plainHash(hash)).digest("hex") }));
  const own = (ids: number[]) => sample(ids.map((id) => [id, `h${id}`]));

  it("the first phone merges with an import of its own backup, told by content", async () => {
    await seedImport([1, 2, 3, 4, 5]);
    // Its rows since: 2 deleted (prefixed hash), 4 edited (same hash), 6 added after the backup.
    const phone = sample([[1, "h1"], [2, "DELETED_2_h2"], [3, "h3"], [4, "h4"], [5, "h5"], [6, "h6"]]);
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, phoneTransactions: 5, phoneHasData: true, phoneSample: phone }, at(5));
    expect(b).toMatchObject({ status: 200, body: { firstPhone: true, foreignImport: false, accountEmpty: false, accountTransactions: 5, mode: "merge", replaced: [] } });
    // Once that phone has sent something, the next phone is a new one after it.
    expect((await pushTx(b.body.token as string, 3, at(6))).status).toBe(200);
    await db.update(s.syncDevices).set({ revokedAt: at(7), revokedReason: "unpaired" });
    const c = await signIn({ deviceName: "Pixel 11", phoneKey: KEY_C, phoneTransactions: 1 }, at(8));
    expect(c).toMatchObject({ status: 409, body: { error: "replaces_phone_data", firstPhone: false, mode: "replace" } });
  });

  it("another phone's import with the same ids is not merged: the first phone is asked, then replaces", async () => {
    await seedImport([1, 2, 3, 4, 5], (id) => `other-phone-${id}`);
    const body = { deviceName: "Pixel 10", phoneKey: KEY_B, phoneTransactions: 5, phoneSample: own([1, 2, 3, 4, 5]) };
    const b = await signIn(body, at(5));
    expect(b).toMatchObject({ status: 409, body: { error: "replaces_phone_data", firstPhone: true, foreignImport: true, mode: "replace", accountTransactions: 5 } });
    // A couple of shared rows (the same SMS on both phones) don't tip it: 2 of 5 is under 80%.
    await db.update(s.syncRows).set({ data: tx(1) }).where(eq(s.syncRows.rev, 1));
    await db.update(s.syncRows).set({ data: tx(2) }).where(eq(s.syncRows.rev, 2));
    expect((await signIn(body, at(6))).body).toMatchObject({ foreignImport: true, mode: "replace" });
    // Agreed: it signs in to replace, with its backup.
    expect(await signIn({ ...body, takeOver: true }, at(7))).toMatchObject({ status: 200, body: { firstPhone: true, mode: "replace" } });
  });

  it("an import whose ids don't overlap the phone's oldest rows is not recognised", async () => {
    await seedImport([101, 102, 103]);
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, phoneTransactions: 3, phoneSample: own([1, 2, 3]) }, at(5));
    expect(b.body).toMatchObject({ error: "replaces_phone_data", foreignImport: true, mode: "replace" });
  });

  it("an account filled only on the website still merges with the first phone", async () => {
    // Rows made on the site: no device, but changed after the start (changedAt > 0).
    await db.insert(s.syncRows).values([1, 2].map((id) => ({ userId: "owner", tbl: "transactions", syncId: randomUUID(), data: tx(id, { transactionHash: `web-${id}` }), changedAt: T0 + id, rev: id })));
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, phoneTransactions: 5, phoneSample: own([1, 2]) }, at(5));
    expect(b).toMatchObject({ status: 200, body: { firstPhone: true, foreignImport: false, mode: "merge" } });
  });

  it("a phone that holds nothing gets the imported account's data; one with only accounts or loans is asked", async () => {
    await seedImport([1, 2, 3], (id) => `other-phone-${id}`);
    const empty = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, phoneSample: [] }, at(5));
    expect(empty).toMatchObject({ status: 200, body: { firstPhone: true, foreignImport: false, mode: "merge" } });
    await db.update(s.syncDevices).set({ revokedAt: at(6), revokedReason: "unpaired" });
    // No transactions to compare, but accounts or loans of its own: never matched by id with the import.
    const loans = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, phoneHasData: true, phoneSample: [] }, at(7));
    expect(loans).toMatchObject({ status: 409, body: { error: "replaces_phone_data", foreignImport: true, mode: "replace" } });
  });

  it("an app that sends no sample is asked (replace), never merged into an import silently", async () => {
    await seedImport([1, 2, 3]);
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, phoneTransactions: 3 }, at(5));
    expect(b.body).toMatchObject({ error: "replaces_phone_data", foreignImport: true, mode: "replace" });
    // An app that doesn't say what it holds at all (no key, no counts) is asked too.
    const old = await signIn({ deviceName: "Old app" }, at(6));
    expect(old).toMatchObject({ status: 409, body: { error: "replaces_phone_data", foreignImport: true } });
    // A sample that isn't well formed counts as none.
    for (const bad of [[{ id: 1, h: "h1" }], [{ id: 1, h: "a".repeat(64) }, { id: 1, h: "a".repeat(64) }], Array.from({ length: 51 }, (_, i) => ({ id: i + 1, h: "a".repeat(64) })), "x"]) {
      expect(sampleOf(bad)).toBeNull();
    }
    expect(plainHash("DELETED_7_MERGED_DELETED_3_abc")).toBe("abc");
  });

  it("a phone without transactions but with things of its own is asked before they are replaced", async () => {
    await phoneA();
    await db.update(s.syncDevices).set({ revokedAt: at(2), revokedReason: "unpaired" });
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, phoneHasData: true }, at(5));
    expect(b).toMatchObject({ status: 409, body: { error: "replaces_phone_data", mode: "replace" } });
    // Only `true` counts.
    expect((await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, phoneHasData: "yes" }, at(6))).status).toBe(200);
  });

  it("an account with only the app's defaults is empty: the phone's data goes up", async () => {
    const a = await signIn({ deviceName: "Pixel 9", phoneKey: KEY_A }, at(0));
    await handlePush(post("/api/sync/push", { batchId: "c", changes: [{ tbl: "categories", syncId: randomUUID(), op: "upsert", changedAt: T0,
      data: { id: 1, name: "Food", color: "#000000", isSystem: true, isIncome: false, displayOrder: 1, createdAt: "2026-11-20T10:00:00", updatedAt: "2026-11-20T10:00:00" } }] }, auth(a.body.token as string)), db, at(1));
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, takeOver: true, phoneTransactions: 50 }, at(5));
    expect(b.body).toMatchObject({ accountEmpty: true, mode: "merge" });
  });
});

describe("older apps and accounts", () => {
  it("an app without a phone key keeps syncing, and its key is filled in by the first call of an updated app", async () => {
    const old = await signIn({ deviceName: "Old app" }, at(0));
    expect(old.status).toBe(200);
    const token = old.body.token as string;
    expect((await pushTx(token, 1, at(1))).status).toBe(200);
    expect((await active())[0]!.phoneKey).toBeNull();
    expect((await pushTx(token, 2, at(2), KEY_A)).status).toBe(200);
    expect((await active())[0]!.phoneKey).toBe(KEY_A);
    // Now it counts as that phone.
    await db.update(s.syncDevices).set({ revokedAt: at(3), revokedReason: "unpaired" });
    expect((await signIn({ deviceName: "Pixel 9", phoneKey: KEY_A, phoneTransactions: 3 }, at(4))).body).toMatchObject({ lastPhone: true, mode: "merge" });
  });

  it("an old app signing in while another phone is active is refused in words it already shows", async () => {
    await phoneA();
    const old = await signIn({ deviceName: "Old app", takeOver: true }, at(5));
    expect(old).toMatchObject({ status: 409, body: { error: "too_many_devices" } });
    expect(old.body.message).toMatch(/signed in on Pixel 9/);
    expect(await active()).toHaveLength(1);
    const status = await handleStatus(new Request("http://localhost/api/sync/status", { headers: auth("pws_" + "x".repeat(43)) }), db, at(6));
    expect(status.status).toBe(401);
  });

  it("an account with several phones keeps them until a phone takes over", async () => {
    for (const name of ["Old 1", "Old 2", "Old 3"]) {
      await db.insert(s.syncDevices).values({ id: randomUUID(), userId: "owner", name, tokenHash: randomUUID(), signInMethod: "code", createdAt: at(0) });
    }
    const b = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B }, at(5));
    expect(b.body).toMatchObject({ error: "phone_in_use", others: 3 });
    expect(await active()).toHaveLength(3);
    const t = await signIn({ deviceName: "Pixel 10", phoneKey: KEY_B, takeOver: true }, at(6));
    expect((t.body.replaced as string[]).sort()).toEqual(["Old 1", "Old 2", "Old 3"]);
    expect((await active()).map((d) => d.name)).toEqual(["Pixel 10"]);
  });
});

describe("migration 0007", () => {
  it("adds the columns, empty, to devices that exist", async () => {
    const pg = new PGlite();
    const files = JSON.parse(readFileSync("drizzle/meta/_journal.json", "utf8")).entries.map((e: { tag: string }) => `${e.tag}.sql`) as string[];
    const run = async (file: string) => {
      for (const st of readFileSync(`drizzle/${file}`, "utf8").split("--> statement-breakpoint").map((x) => x.trim()).filter(Boolean)) await pg.exec(st);
    };
    for (const f of files.filter((f) => f < "0007")) await run(f);
    await pg.exec(`insert into "user" (id, name, email) values ('u', 'U', 'u@example.test');
      insert into sync_devices (id, user_id, name, token_hash) values ('d1', 'u', 'Phone', 'h1');
      insert into sync_devices (id, user_id, name, token_hash, revoked_at) values ('d2', 'u', 'Old', 'h2', now());`);
    await run("0007_one_phone.sql");
    const rows = (await pg.query(`select id, phone_key, revoked_reason, revoked_by, revoked_at is not null as revoked from sync_devices order by id`)).rows;
    expect(rows).toEqual([
      { id: "d1", phone_key: null, revoked_reason: null, revoked_by: null, revoked: false },
      { id: "d2", phone_key: null, revoked_reason: null, revoked_by: null, revoked: true },
    ]);
  });
});
