import { beforeEach, describe, expect, it } from "vitest";
import { createAuth, hasOwner } from "./auth";
import type { Db } from "./db";
import { user } from "./db/schema";
import { testDb } from "./testing";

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
const signUp = (token?: string, body: object = owner) => post("/sign-up/email", body, token ? { "x-setup-token": token } : {});

beforeEach(async () => {
  ip++;
  process.env.BETTER_AUTH_SECRET = "test-secret-test-secret-test-secret-1234";
  process.env.SETUP_TOKEN = TOKEN;
  db = await testDb();
  auth = createAuth(db);
});

describe("owner account", () => {
  it("needs the setup token", async () => {
    expect((await signUp()).status).toBe(403);
    expect((await signUp("wrong")).status).toBe(403);
    expect(await hasOwner(db)).toBe(false);
  });

  it("is refused when the server has no usable token", async () => {
    process.env.SETUP_TOKEN = "";
    expect((await signUp("")).status).toBe(403);
    process.env.SETUP_TOKEN = "short";
    expect((await signUp("short")).status).toBe(403);
  });

  it("is created once, then sign-up closes", async () => {
    const r = await signUp(TOKEN); expect(r.status, await r.text()).toBe(200);
    expect((await signUp(TOKEN, { ...owner, email: "two@example.test" })).status).toBe(403);
  });

  it("can't be joined by a second one even in the database", async () => {
    await signUp(TOKEN);
    await expect(db.insert(user).values({ id: "x", name: "x", email: "x@example.test" })).rejects.toThrow();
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
    expect(await auth.api.getSession({ headers: new Headers() })).toBeNull();
  });

  it("limits sign-in tries", async () => {
    await signUp(TOKEN);
    const wrong = () => post("/sign-in/email", { ...owner, password: "not-the-password" });
    for (let i = 0; i < 5; i++) expect((await wrong()).status).toBe(401);
    expect((await wrong()).status).toBe(429);
  });
});
