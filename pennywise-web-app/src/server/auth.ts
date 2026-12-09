import "server-only";
import { timingSafeEqual, createHash } from "node:crypto";
import { drizzleAdapter } from "@better-auth/drizzle-adapter";
import { betterAuth } from "better-auth";
import { APIError, createAuthMiddleware } from "better-auth/api";
import { nextCookies } from "better-auth/next-js";
import { type Db, getDb } from "./db";
import * as schema from "./db/schema";
import { INVITE_COOKIE, INVITE_HEADER, claimInvite, markInviteUsedBy, usableInvite } from "./invites";

export const MIN_PASSWORD = 12;
export const SETUP_HEADER = "x-setup-token";
/** What every refused sign-up says, whatever the reason: it never tells whether an email is known. */
export const NEEDS_INVITE = "Sign-up needs an invite.";
/** The `?error=` code a refused Google sign-up comes back to the sign-in page with. */
export const NEEDS_INVITE_CODE = "invite_required";

const digest = (s: string) => createHash("sha256").update(s).digest();

export function setupTokenMatches(given: string | null | undefined): boolean {
  const expected = process.env.SETUP_TOKEN ?? "";
  return expected.length >= 16 && !!given && timingSafeEqual(digest(given), digest(expected));
}

/** Whether anyone has an account yet. With none, the site offers first-run setup. */
export async function hasUsers(db: Db): Promise<boolean> {
  return (await db.select({ id: schema.user.id }).from(schema.user).limit(1)).length > 0;
}

/** Google sign-in is on only when both its settings are there. */
export const googleEnabled = () => !!process.env.GOOGLE_CLIENT_ID && !!process.env.GOOGLE_CLIENT_SECRET;

export type Role = "admin" | "member";

function cookieFrom(headers: Headers | undefined, name: string): string | null {
  for (const part of headers?.get("cookie")?.split(";") ?? []) {
    const [k, ...v] = part.trim().split("=");
    if (k === name) {
      try { return decodeURIComponent(v.join("=")); } catch { return null; }
    }
  }
  return null;
}

/** What a sign-up request carries: the endpoint's path and the request's headers. */
interface SignUpContext { path?: string; headers?: Headers }

/** Invites claimed by a sign-up in flight, so the new user can be recorded on it once created. */
const claimed = new WeakMap<object, string>();

/**
 * Every new user passes here, by email or by Google. The first one needs SETUP_TOKEN and
 * becomes the admin; everyone after needs an unused invite, which this uses up. Anything
 * else is refused with the same words.
 */
export async function admitNewUser<U extends object>(db: Db, user: U, ctx: SignUpContext | null): Promise<{ data: U & { role: Role; firstUser: boolean } }> {
  const headers = ctx?.headers;
  if (setupTokenMatches(headers?.get(SETUP_HEADER)) && !(await hasUsers(db))) {
    // The unique index on first_user stops a second setup racing this one.
    return { data: { ...user, role: "admin", firstUser: true } };
  }
  const token = ctx?.path === "/sign-up/email" ? headers?.get(INVITE_HEADER) : cookieFrom(headers, INVITE_COOKIE);
  const invite = await claimInvite(db, token);
  if (!invite) throw new APIError("FORBIDDEN", { code: NEEDS_INVITE_CODE, message: NEEDS_INVITE });
  if (ctx) claimed.set(ctx, invite.id);
  return { data: { ...user, role: "member", firstUser: false } };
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
    socialProviders: googleEnabled()
      ? {
        google: {
          clientId: process.env.GOOGLE_CLIENT_ID!,
          clientSecret: process.env.GOOGLE_CLIENT_SECRET!,
          prompt: "select_account",
          // An address Google hasn't confirmed is no address: the sign-in stops ("email_not_found").
          mapProfileToUser: (p) => (p.email_verified ? {} : { email: undefined }),
        },
      }
      : {},
    // A password user may add Google when Google's (confirmed) address is theirs.
    account: { accountLinking: { enabled: true, trustedProviders: ["google"], requireLocalEmailVerified: false } },
    user: {
      additionalFields: {
        role: { type: "string", input: false, defaultValue: "member" },
        firstUser: { type: "boolean", input: false, defaultValue: false, returned: false, fieldName: "firstUser" },
      },
    },
    session: { expiresIn: 60 * 60 * 24 * 14, updateAge: 60 * 60 * 24 },
    advanced: { useSecureCookies: baseURL.startsWith("https://") },
    onAPIError: { errorURL: `${baseURL}/sign-in` },
    rateLimit: {
      enabled: true,
      window: 60,
      max: 60,
      customRules: {
        "/sign-in/email": { window: 60, max: 5 },
        "/sign-up/email": { window: 60, max: 5 },
        "/sign-in/social": { window: 60, max: 10 },
      },
    },
    hooks: {
      // A refusal before any work, so a sign-up without an invite learns nothing (not even
      // whether the email has an account). admitNewUser checks again, and claims the invite.
      before: createAuthMiddleware(async (ctx) => {
        if (ctx.path !== "/sign-up/email") return;
        const h = ctx.headers;
        const setup = setupTokenMatches(h?.get(SETUP_HEADER)) && !(await hasUsers(db));
        if (!setup && !(await usableInvite(db, h?.get(INVITE_HEADER)))) {
          throw new APIError("FORBIDDEN", { code: NEEDS_INVITE_CODE, message: NEEDS_INVITE });
        }
      }),
    },
    databaseHooks: {
      user: {
        create: {
          before: (user, ctx) => admitNewUser(db, user, ctx as SignUpContext | null),
          after: async (user, ctx) => {
            const id = ctx ? claimed.get(ctx) : undefined;
            if (id) await markInviteUsedBy(db, id, user.id);
          },
        },
      },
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

/** Who is signed in. Every page, action and route scopes its data to `id`. */
export interface SignedIn { id: string; name: string; email: string; role: Role }

/** The signed-in user, or null. Every page, action and route calls this itself. */
export async function userFrom(headers: Headers): Promise<SignedIn | null> {
  const auth = await getAuth();
  const u = (await auth.api.getSession({ headers }))?.user;
  if (!u) return null;
  return { id: u.id, name: u.name, email: u.email, role: (u as { role?: string }).role === "admin" ? "admin" : "member" };
}
