import "server-only";
import { timingSafeEqual, createHash } from "node:crypto";
import { drizzleAdapter } from "@better-auth/drizzle-adapter";
import { betterAuth } from "better-auth";
import { APIError, createAuthMiddleware } from "better-auth/api";
import { nextCookies } from "better-auth/next-js";
import { type Db, getDb } from "./db";
import * as schema from "./db/schema";

export const MIN_PASSWORD = 12;
export const SETUP_HEADER = "x-setup-token";

const digest = (s: string) => createHash("sha256").update(s).digest();

export function setupTokenMatches(given: string | null | undefined): boolean {
  const expected = process.env.SETUP_TOKEN ?? "";
  return expected.length >= 16 && !!given && timingSafeEqual(digest(given), digest(expected));
}

export async function hasOwner(db: Db): Promise<boolean> {
  return (await db.select({ id: schema.user.id }).from(schema.user).limit(1)).length > 0;
}

export function createAuth(db: Db) {
  const baseURL = process.env.BETTER_AUTH_URL ?? "http://localhost:3400";
  const secret = process.env.BETTER_AUTH_SECRET ?? "";
  if (secret.length < 32) throw new Error("BETTER_AUTH_SECRET must be at least 32 characters");
  return betterAuth({
    baseURL,
    secret,
    telemetry: { enabled: false },
    database: drizzleAdapter(db, { provider: "pg", schema }),
    emailAndPassword: { enabled: true, minPasswordLength: MIN_PASSWORD },
    session: { expiresIn: 60 * 60 * 24 * 14, updateAge: 60 * 60 * 24 },
    advanced: { useSecureCookies: baseURL.startsWith("https://") },
    rateLimit: {
      enabled: true,
      window: 60,
      max: 60,
      customRules: {
        "/sign-in/email": { window: 60, max: 5 },
        "/sign-up/email": { window: 60, max: 5 },
      },
    },
    hooks: {
      before: createAuthMiddleware(async (ctx) => {
        if (ctx.path !== "/sign-up/email") return;
        if (!setupTokenMatches(ctx.headers?.get(SETUP_HEADER)) || (await hasOwner(db))) {
          throw new APIError("FORBIDDEN", { message: "Setup is not available." });
        }
      }),
    },
    plugins: [nextCookies()],
  });
}

const store = globalThis as unknown as { pennywiseAuth?: Promise<ReturnType<typeof createAuth>> };

export function getAuth() {
  store.pennywiseAuth ??= getDb()
    .then(createAuth)
    .catch((e) => {
      store.pennywiseAuth = undefined;
      throw e;
    });
  return store.pennywiseAuth;
}

/** The signed-in owner, or null. Every page, action and route calls this itself. */
export async function ownerFrom(headers: Headers) {
  const auth = await getAuth();
  return (await auth.api.getSession({ headers }))?.user ?? null;
}
