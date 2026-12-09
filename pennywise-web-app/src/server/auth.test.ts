import { eq } from "drizzle-orm";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { NEEDS_INVITE, admitNewUser, createAuth, hasUsers } from "./auth";
import type { Db } from "./db";
import { invite, user } from "./db/schema";
import { INVITE_COOKIE, createInvite, revokeInvite } from "./invites";
import { addUser, testDb } from "./testing";

const TOKEN = "test-setup-token-0123456789";
let db: Db;
let ip = 0; // the rate limiter counts per address, in memory: each test gets its own
let auth: ReturnType<typeof createAuth>;

const post = (path: string, body: object, headers: Record<string, string> = {}) =>
  auth.handler(new Request(`http://localhost:3400/api/auth${path}`, {
    method: "POST",
    headers: { "Content-Type": "application/json", Origin: "http://localhost:3400", "X-Forwarded-For": `192.0.2.${ip}`, ...headers },
    body: JSON.stringify(body),
  }));
const owner = { name: "Owner", email: "owner@example.test", password: "test-password-123" };
const friend = { name: "Friend", email: "friend@example.test", password: "friend-password-123" };
const signUp = (token?: string, body: object = owner) => post("/sign-up/email", body, token ? { "x-setup-token": token } : {});
const withInvite = (token: string, body: object = friend) => post("/sign-up/email", body, { "x-invite-token": token });
const roleOf = async (email: string) => (await db.select({ role: user.role }).from(user).where(eq(user.email, email)))[0]?.role;

beforeEach(async () => {
  ip++;
  process.env.BETTER_AUTH_SECRET = "test-secret-test-secret-test-secret-1234";
  process.env.SETUP_TOKEN = TOKEN;
  delete process.env.GOOGLE_CLIENT_ID;
  delete process.env.GOOGLE_CLIENT_SECRET;
  db = await testDb();
  auth = createAuth(db);
});
afterEach(() => {
  delete process.env.GOOGLE_CLIENT_ID;
  delete process.env.GOOGLE_CLIENT_SECRET;
});

describe("first account", () => {
  it("needs the setup token", async () => {
    expect((await signUp()).status).toBe(403);
    expect((await signUp("wrong")).status).toBe(403);
    expect(await hasUsers(db)).toBe(false);
  });

  it("is refused when the server has no usable token", async () => {
    process.env.SETUP_TOKEN = "";
    expect((await signUp("")).status).toBe(403);
    process.env.SETUP_TOKEN = "short";
    expect((await signUp("short")).status).toBe(403);
  });

  it("is created once, as the admin; then the token opens nothing", async () => {
    const r = await signUp(TOKEN); expect(r.status, await r.text()).toBe(200);
    expect(await roleOf(owner.email)).toBe("admin");
    const again = await signUp(TOKEN, { ...owner, email: "two@example.test" });
    expect(again.status).toBe(403);
    expect((await again.json()).message).toBe(NEEDS_INVITE);
  });

  it("can't be made twice even by two setups racing (the database says no)", async () => {
    await db.insert(user).values({ id: "x", name: "x", email: "x@example.test", firstUser: true });
    await expect(db.insert(user).values({ id: "y", name: "y", email: "y@example.test", firstUser: true })).rejects.toThrow();
  });

  it("signs in with the right password only, in an HttpOnly cookie", async () => {
    await signUp(TOKEN);
    expect((await post("/sign-in/email", { ...owner, password: "not-the-password" })).status).toBe(401);
    const ok = await post("/sign-in/email", owner);
    expect(ok.status).toBe(200);
    const cookie = ok.headers.get("set-cookie")!;
    expect(cookie).toMatch(/HttpOnly/i);
    expect(cookie).toMatch(/SameSite=Lax/i);
    const session = await auth.api.getSession({ headers: new Headers({ cookie: cookie.split(";")[0]! }) });
    expect(session?.user.email).toBe(owner.email);
    expect((session?.user as { role?: string }).role).toBe("admin");
    expect(await auth.api.getSession({ headers: new Headers() })).toBeNull();
  });

  it("limits sign-in tries", async () => {
    await signUp(TOKEN);
    const wrong = () => post("/sign-in/email", { ...owner, password: "not-the-password" });
    for (let i = 0; i < 5; i++) expect((await wrong()).status).toBe(401);
    expect((await wrong()).status).toBe(429);
  });
});

describe("sign-up by invite", () => {
  let admin: string;
  beforeEach(async () => { admin = await addUser(db, "admin-1", "admin"); });

  it("needs an invite, and says only that, whether or not the email is known", async () => {
    const none = await post("/sign-up/email", friend);
    const known = await post("/sign-up/email", { ...friend, email: "admin-1@example.test" });
    const junk = await withInvite("not-a-real-token");
    for (const r of [none, known, junk]) {
      expect(r.status).toBe(403);
      expect((await r.json()).message).toBe(NEEDS_INVITE);
    }
    expect(await roleOf(friend.email)).toBeUndefined();
  });

  it("makes a member with a good invite, and uses the invite up", async () => {
    const { token, invite: row } = await createInvite(db, admin, { note: "for a friend" });
    const r = await withInvite(token); expect(r.status, await r.text()).toBe(200);
    expect(await roleOf(friend.email)).toBe("member");
    const [used] = await db.select().from(invite).where(eq(invite.id, row.id));
    const [made] = await db.select().from(user).where(eq(user.email, friend.email));
    expect(used!.usedAt).not.toBeNull();
    expect(used!.usedBy).toBe(made!.id);
    expect((await withInvite(token, { ...friend, email: "third@example.test" })).status).toBe(403);
  });

  it("refuses an expired or revoked invite", async () => {
    const old = await createInvite(db, admin, {}, new Date(Date.now() - 8 * 24 * 3600 * 1000));
    expect((await withInvite(old.token)).status).toBe(403);
    const revoked = await createInvite(db, admin);
    expect(await revokeInvite(db, revoked.invite.id)).toBe(true);
    expect((await withInvite(revoked.token)).status).toBe(403);
    expect(await roleOf(friend.email)).toBeUndefined();
  });

  it("lets only one of two sign-ups racing on one invite through", async () => {
    const { token } = await createInvite(db, admin);
    const r = await Promise.all([withInvite(token), withInvite(token, { ...friend, email: "other@example.test" })]);
    expect(r.map((x) => x.status).sort()).toEqual([200, 403]);
    expect(await db.select().from(user)).toHaveLength(2);
  });

  it("never takes a role from the request", async () => {
    const { token } = await createInvite(db, admin);
    const r = await withInvite(token, { ...friend, role: "admin", firstUser: true });
    if (r.status === 200) expect(await roleOf(friend.email)).toBe("member");
    else expect(r.status).toBe(400);
    const [row] = await db.select().from(user).where(eq(user.email, friend.email));
    expect(row?.firstUser ?? false).toBe(false);
  });

  it("ignores the setup token once anyone has an account", async () => {
    expect((await signUp(TOKEN, friend)).status).toBe(403);
  });
});

describe("Google sign-up (the gate every new user passes)", () => {
  const oauth = (cookie?: string) => ({ path: "/callback/:id", headers: new Headers(cookie ? { cookie } : {}) });
  const newUser = { name: "G", email: "g@example.test", emailVerified: true };

  it("admits a new Google user only with the invite cookie, and uses it up", async () => {
    const admin = await addUser(db, "admin-2", "admin");
    const { token } = await createInvite(db, admin);
    await expect(admitNewUser(db, newUser, oauth())).rejects.toThrow(NEEDS_INVITE);
    await expect(admitNewUser(db, newUser, oauth(`${INVITE_COOKIE}=nope`))).rejects.toThrow(NEEDS_INVITE);
    const ok = await admitNewUser(db, newUser, oauth(`other=1; ${INVITE_COOKIE}=${token}`));
    expect(ok.data).toMatchObject({ role: "member", firstUser: false });
    await expect(admitNewUser(db, newUser, oauth(`${INVITE_COOKIE}=${token}`))).rejects.toThrow(NEEDS_INVITE);
  });

  it("doesn't take an invite header on the Google path, nor a cookie on the email one", async () => {
    const admin = await addUser(db, "admin-3", "admin");
    const { token } = await createInvite(db, admin);
    await expect(admitNewUser(db, newUser, { path: "/callback/:id", headers: new Headers({ "x-invite-token": token }) })).rejects.toThrow(NEEDS_INVITE);
    await expect(admitNewUser(db, newUser, { path: "/sign-up/email", headers: new Headers({ cookie: `${INVITE_COOKIE}=${token}` }) })).rejects.toThrow(NEEDS_INVITE);
  });

  it("refuses anyone when there's no request at all", async () => {
    await addUser(db, "admin-4", "admin");
    await expect(admitNewUser(db, newUser, null)).rejects.toThrow(NEEDS_INVITE);
  });

  it("is off without both settings, and starts at Google with them", async () => {
    const start = () => post("/sign-in/social", { provider: "google", callbackURL: "/" });
    expect((await start()).ok).toBe(false);
    process.env.GOOGLE_CLIENT_ID = "test-client-id.apps.example.test";
    expect((await start()).ok).toBe(false); // the secret is missing too
    process.env.GOOGLE_CLIENT_SECRET = "test-client-secret";
    auth = createAuth(db);
    const r = await start();
    expect(r.status).toBe(200);
    const url = new URL(((await r.json()) as { url: string }).url);
    expect(url.origin).toBe("https://accounts.google.com");
    expect(url.searchParams.get("redirect_uri")).toBe("http://localhost:3400/api/auth/callback/google");
  });

  it("links Google to a password account only as a trusted provider with a confirmed address", () => {
    const linking = auth.options.account?.accountLinking;
    expect(linking).toMatchObject({ enabled: true, trustedProviders: ["google"] });
    process.env.GOOGLE_CLIENT_ID = "id";
    process.env.GOOGLE_CLIENT_SECRET = "secret";
    const google = createAuth(db).options.socialProviders?.google as unknown as { mapProfileToUser: (p: { email: string; email_verified: boolean }) => object };
    expect(google.mapProfileToUser({ email: "g@example.test", email_verified: true })).toEqual({});
    expect(google.mapProfileToUser({ email: "g@example.test", email_verified: false })).toEqual({ email: undefined });
  });
});
