import { createSign, generateKeyPairSync } from "node:crypto";
import { and, eq } from "drizzle-orm";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { createAuth } from "../auth";
import type { Db } from "../db";
import * as s from "../db/schema";
import { addUser, testDb } from "../testing";
import { RateLimiter, handleStatus, handleUnpair } from "./api";
import { MAX_DEVICES, listDevices, revokeDevice } from "./devices";
import { type KeySource, googleKeys, verifyGoogleIdToken } from "./google-id-token";
import { type PasswordHasher, handleConfig, handleGoogleSignIn, handlePasswordSignIn } from "./sign-in";

// Made-up Google: a test key pair and its JWKS. No real client id, account or secret anywhere.
const WEB_CLIENT = "test-web-client.apps.example.test";
const KID = "test-key-1";
const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
const other = generateKeyPairSync("rsa", { modulusLength: 2048 });
const testKeys: KeySource = async (kid) => (kid === KID ? publicKey : null);

const T0 = 1_796_000_000_000;
const sec = (ms: number) => Math.floor(ms / 1000);

function jwt(claims: Record<string, unknown>, opts: { kid?: string; alg?: string; key?: typeof privateKey } = {}) {
  const enc = (o: object) => Buffer.from(JSON.stringify(o)).toString("base64url");
  const head = enc({ alg: opts.alg ?? "RS256", kid: opts.kid ?? KID, typ: "JWT" });
  const body = enc(claims);
  const sig = createSign("RSA-SHA256").update(`${head}.${body}`).sign(opts.key ?? privateKey).toString("base64url");
  return `${head}.${body}.${sig}`;
}
const googleClaims = (extra: Record<string, unknown> = {}) => ({
  iss: "https://accounts.google.com", aud: WEB_CLIENT, sub: "1000001", email: "owner@example.test", email_verified: true,
  name: "Owner", iat: sec(T0) - 10, exp: sec(T0) + 3600, ...extra,
});

let db: Db;
let hasher: PasswordHasher;
let ip = 0;
const noLimit = () => new RateLimiter(1_000_000, 60_000);
const req = (path: string, body: unknown, addr = `198.51.100.${++ip % 250}`) => new Request(`http://localhost${path}`, {
  method: "POST", headers: { "Content-Type": "application/json", "X-Forwarded-For": addr }, body: typeof body === "string" ? body : JSON.stringify(body),
});
const PASSWORD = "test-password-123";
const answer = async (r: Response) => ({ status: r.status, body: (await r.json()) as Record<string, unknown>, retry: r.headers.get("retry-after") });

const signIn = (body: unknown, o: { limiter?: RateLimiter; lockout?: RateLimiter; now?: Date; addr?: string } = {}) =>
  handlePasswordSignIn(req("/api/sync/sign-in", body, o.addr), db, { hasher, limiter: o.limiter ?? noLimit(), lockout: o.lockout ?? new RateLimiter(5, 15 * 60_000), now: o.now ?? new Date(T0) }).then(answer);
const google = (idToken: unknown, o: { limiter?: RateLimiter; keys?: KeySource; now?: Date; addr?: string } = {}) =>
  handleGoogleSignIn(req("/api/sync/sign-in/google", { idToken, deviceName: "Pixel" }, o.addr), db, { keys: o.keys ?? testKeys, limiter: o.limiter ?? noLimit(), now: o.now ?? new Date(T0) }).then(answer);

async function addPasswordUser(id: string, email: string) {
  await db.insert(s.user).values({ id, name: `User ${id}`, email });
  await db.insert(s.account).values({ id: `acc-${id}`, accountId: id, providerId: "credential", userId: id, password: await hasher.hash(PASSWORD) });
}

beforeEach(async () => {
  process.env.BETTER_AUTH_SECRET = "test-secret-test-secret-test-secret-1234";
  process.env.GOOGLE_CLIENT_ID = WEB_CLIENT;
  process.env.GOOGLE_CLIENT_SECRET = "test-secret-not-real";
  db = await testDb();
  hasher = (await createAuth(db).$context).password;
  await addPasswordUser("owner", "owner@example.test");
});
afterEach(() => {
  delete process.env.GOOGLE_CLIENT_ID;
  delete process.env.GOOGLE_CLIENT_SECRET;
});

describe("config", () => {
  it("says which sign-ins are on, with the public web client id", async () => {
    const c = await answer(handleConfig());
    expect(c.body).toMatchObject({ server: "PennyWise", protocol: 1, signIn: { password: true, google: true, code: true }, google: { webClientId: WEB_CLIENT } });
    expect(JSON.stringify(c.body)).not.toContain("test-secret-not-real");
    delete process.env.GOOGLE_CLIENT_SECRET;
    const off = await answer(handleConfig());
    expect(off.body).toMatchObject({ signIn: { google: false }, google: null });
  });
});

describe("password sign-in", () => {
  it("gives a device token that syncs, listed as signed in with a password", async () => {
    const r = await signIn({ email: " Owner@Example.test ", password: PASSWORD, deviceName: "Pixel 8" });
    expect(r.status).toBe(200);
    expect(r.body.token).toMatch(/^pws_[A-Za-z0-9_-]{43}$/);
    expect(r.body.account).toEqual({ email: "owner@example.test", name: "User owner" });
    const st = await answer(await handleStatus(new Request("http://localhost/api/sync/status", { headers: { Authorization: `Bearer ${r.body.token as string}` } }), db));
    expect(st.status).toBe(200);
    expect(st.body).toMatchObject({ device: { name: "Pixel 8", signInMethod: "password" }, account: { email: "owner@example.test" } });
    expect((await listDevices(db, "owner")).map((d) => d.signInMethod)).toEqual(["password"]);
    // The password is in no stored row.
    expect(JSON.stringify(await db.select().from(s.syncDevices))).not.toContain(PASSWORD);
  });

  it("refuses a wrong password and an unknown email the same way", async () => {
    const wrong = await signIn({ email: "owner@example.test", password: "not-the-password" });
    const unknown = await signIn({ email: "nobody@example.test", password: PASSWORD });
    expect(wrong.status).toBe(401);
    expect(unknown).toEqual({ ...wrong, body: wrong.body });
    expect(await listDevices(db, "owner")).toEqual([]);
  });

  it("refuses a Google-only user (no password) like a wrong password", async () => {
    await addUser(db, "g");
    await db.insert(s.account).values({ id: "acc-g", accountId: "2000002", providerId: "google", userId: "g" });
    expect((await signIn({ email: "g@example.test", password: PASSWORD })).body.error).toBe("sign_in_failed");
  });

  it("locks an email after 5 wrong passwords, even with the right one, until the window passes", async () => {
    const lockout = new RateLimiter(5, 15 * 60_000);
    for (let i = 0; i < 5; i++) expect((await signIn({ email: "owner@example.test", password: `wrong-password-${i}` }, { lockout })).status).toBe(401);
    const locked = await signIn({ email: "owner@example.test", password: PASSWORD }, { lockout, now: new Date(T0 + 1000) });
    expect(locked.status).toBe(429);
    expect(locked.body.error).toBe("rate_limited");
    expect(Number(locked.retry)).toBeGreaterThan(0);
    expect((await signIn({ email: "owner@example.test", password: PASSWORD }, { lockout, now: new Date(T0 + 15 * 60_000 + 1) })).status).toBe(200);
  });

  it("rate-limits by address, with Retry-After", async () => {
    const limiter = new RateLimiter(10, 15 * 60_000);
    for (let i = 0; i < 10; i++) await signIn({ email: `n${i}@example.test`, password: PASSWORD }, { limiter, addr: "203.0.113.9" });
    const r = await signIn({ email: "owner@example.test", password: PASSWORD }, { limiter, addr: "203.0.113.9" });
    expect(r.status).toBe(429);
    expect(r.retry).toBe("900");
  });

  it("refuses bad bodies", async () => {
    expect((await signIn("[]")).status).toBe(400);
    expect((await signIn({ email: "owner@example.test" })).status).toBe(400);
    expect((await signIn("not json")).status).toBe(400);
  });

  it("refuses an older app (no phone key) while another phone is signed in, like pairing", async () => {
    expect(MAX_DEVICES).toBe(10);
    expect((await signIn({ email: "owner@example.test", password: PASSWORD })).status).toBe(200);
    const r = await signIn({ email: "owner@example.test", password: PASSWORD });
    expect(r.status).toBe(409);
    expect(r.body.error).toBe("too_many_devices");
    const [d] = await listDevices(db, "owner");
    await revokeDevice(db, "owner", d!.id);
    expect((await signIn({ email: "owner@example.test", password: PASSWORD })).status).toBe(200);
  });

  it("unpairs like a paired phone: the token stops working", async () => {
    const r = await signIn({ email: "owner@example.test", password: PASSWORD });
    const auth = { Authorization: `Bearer ${r.body.token as string}` };
    expect((await handleUnpair(new Request("http://localhost/api/sync/unpair", { method: "POST", headers: auth }), db)).status).toBe(200);
    expect((await handleStatus(new Request("http://localhost/api/sync/status", { headers: auth }), db)).status).toBe(401);
  });
});

describe("Google sign-in", () => {
  it("signs in a user whose email matches, linking Google to them as the site does", async () => {
    const r = await google(jwt(googleClaims()));
    expect(r.status, JSON.stringify(r.body)).toBe(200);
    expect(r.body.account).toMatchObject({ email: "owner@example.test" });
    expect((await listDevices(db, "owner")).map((d) => d.signInMethod)).toEqual(["google"]);
    const links = await db.select().from(s.account).where(and(eq(s.account.userId, "owner"), eq(s.account.providerId, "google")));
    expect(links.map((l) => l.accountId)).toEqual(["1000001"]);
    // Next time the link is used, even after the Google address changed.
    await revokeDevice(db, "owner", (await listDevices(db, "owner"))[0]!.id);
    const again = await google(jwt(googleClaims({ email: "renamed@example.test" })));
    expect(again.status).toBe(200);
    expect((await listDevices(db, "owner")).length).toBe(1);
  });

  it("never makes an account: an unknown Google account needs an invite on the website", async () => {
    const r = await google(jwt(googleClaims({ sub: "3000003", email: "stranger@example.test" })));
    expect(r.status).toBe(403);
    expect(r.body.error).toBe("needs_invite");
    expect((await db.select().from(s.user)).map((u) => u.id)).toEqual(["owner"]);
    expect(await db.select().from(s.syncDevices)).toEqual([]);
  });

  it("refuses an unconfirmed email", async () => {
    expect((await google(jwt(googleClaims({ email_verified: false })))).body.error).toBe("google_email_unverified");
  });

  it("refuses another app's token (wrong audience), a wrong issuer, an expired token", async () => {
    expect((await google(jwt(googleClaims({ aud: "someone-elses-client.apps.example.test" })))).body.error).toBe("google_token_invalid");
    expect((await google(jwt(googleClaims({ iss: "https://evil.example.test" })))).body.error).toBe("google_token_invalid");
    expect((await google(jwt(googleClaims({ exp: sec(T0) - 120 })))).body.error).toBe("google_token_invalid");
    expect(await db.select().from(s.syncDevices)).toEqual([]);
  });

  it("refuses a forged signature, an unknown key, alg none and junk", async () => {
    expect((await google(jwt(googleClaims(), { key: other.privateKey }))).status).toBe(401);
    expect((await google(jwt(googleClaims(), { kid: "unknown" }))).status).toBe(401);
    const [h, p] = jwt(googleClaims(), { alg: "none" }).split(".");
    expect((await google(`${h}.${p}.`)).status).toBe(401);
    expect((await google("a.b.c")).status).toBe(401);
    expect((await google(42)).status).toBe(400);
  });

  it("is off when the site has no Google client", async () => {
    delete process.env.GOOGLE_CLIENT_SECRET;
    expect((await google(jwt(googleClaims()))).body.error).toBe("google_off");
  });

  it("answers 503 when Google's keys can't be fetched", async () => {
    const r = await google(jwt(googleClaims()), { keys: async () => { throw new Error("offline"); } });
    expect(r.status).toBe(503);
  });

  it("refuses an older app while another phone is signed in, and is rate-limited", async () => {
    expect((await google(jwt(googleClaims()))).status).toBe(200);
    expect((await google(jwt(googleClaims()))).body.error).toBe("too_many_devices");
    const limiter = new RateLimiter(1, 60_000);
    await google(jwt(googleClaims()), { limiter, addr: "203.0.113.20" });
    const r = await google(jwt(googleClaims()), { limiter, addr: "203.0.113.20" });
    expect(r.status).toBe(429);
    expect(r.retry).toBe("60");
  });
});

describe("Google's keys", () => {
  it("are fetched once, kept for max-age, and fetched again for an unknown key id", async () => {
    let calls = 0;
    const jwk = { ...publicKey.export({ format: "jwk" }), kid: KID, alg: "RS256", use: "sig" };
    const fetcher = (async () => { calls++; return Response.json({ keys: [jwk] }, { headers: { "Cache-Control": "public, max-age=3600" } }); }) as typeof fetch;
    let clock = T0;
    const keys = googleKeys(fetcher, "https://keys.example.test/certs", () => clock);
    const ok = await verifyGoogleIdToken(jwt(googleClaims()), [WEB_CLIENT], keys, new Date(T0));
    expect(ok.ok).toBe(true);
    await verifyGoogleIdToken(jwt(googleClaims()), [WEB_CLIENT], keys, new Date(T0));
    expect(calls).toBe(1);
    expect(await keys("rotated")).toBeNull(); // not again within the minute
    expect(calls).toBe(1);
    clock += 61_000;
    expect(await keys("rotated")).toBeNull();
    expect(calls).toBe(2);
    clock += 3600_000; // past max-age: fetched again even for a known key
    expect(await keys(KID)).not.toBeNull();
    expect(calls).toBe(3);
  });
});
