import "server-only";
import { randomBytes } from "node:crypto";
import { and, eq } from "drizzle-orm";
import pkg from "../../../package.json";
import { MIN_PASSWORD, getAuth, googleEnabled } from "../auth";
import type { Db } from "../db";
import * as s from "../db/schema";
import { RateLimiter, body, cleanName, clientIp, deviceBody, err, json, phoneRefusal } from "./api";
import { type DeviceResult, type PhoneClaim, type SignInMethod, phoneClaimOf, signInDevice } from "./devices";
import { type KeySource, googleKeys, verifyGoogleIdToken } from "./google-id-token";

/**
 * Signing in on the phone (docs/sync-protocol.md, "Sign in"): email and password, or a Google
 * ID token, answered with the same device token a pairing code gives. Signing in never makes
 * an account: someone without one signs up on the website with an invite first.
 */

/** Sign-in attempts per address (password and Google together): 10 in 15 minutes. */
export const signInLimiter = new RateLimiter(10, 15 * 60_000);
/** Wrong passwords per email: after 5 in 15 minutes the email is locked until the oldest ages out. */
export const passwordLockout = new RateLimiter(5, 15 * 60_000);
/** Longer than this is never a password of ours, and isn't worth hashing. */
const MAX_PASSWORD = 128;

/** The site's own password hashing (better-auth's), so the phone checks exactly what the site does. */
export interface PasswordHasher {
  hash(password: string): Promise<string>;
  verify(data: { hash: string; password: string }): Promise<boolean>;
}
const siteHasher = async (): Promise<PasswordHasher> => (await (await getAuth()).$context).password;

/** The client ids a Google ID token may be for: the site's (web) client id. */
export const googleAudiences = () => (process.env.GOOGLE_CLIENT_ID ? [process.env.GOOGLE_CLIENT_ID] : []);
let defaultKeys: KeySource | undefined;
const keys = () => (defaultKeys ??= googleKeys());

const tooMany = (retryAfter: number) =>
  err(429, "rate_limited", "Too many tries. Wait a few minutes and try again.", { "Retry-After": String(retryAfter) });

async function jsonBody(req: Request): Promise<Record<string, unknown> | null> {
  try {
    const b = JSON.parse((await body(req, 16 * 1024)) ?? "") as unknown;
    return typeof b === "object" && b !== null && !Array.isArray(b) ? (b as Record<string, unknown>) : null;
  } catch {
    return null;
  }
}

/** Called only once the credentials are right: before that nothing about the account is said. */
async function deviceAnswer(db: Db, userId: string, name: string, method: SignInMethod, now: Date, claim: PhoneClaim): Promise<Response> {
  const r: DeviceResult = await signInDevice(db, userId, name, method, now, claim);
  if (!r.ok) return phoneRefusal(r, claim)!;
  const [u] = await db.select({ email: s.user.email, name: s.user.name }).from(s.user).where(eq(s.user.id, userId)).limit(1);
  return json({ ...deviceBody(r), account: { email: u?.email ?? null, name: u?.name ?? null } });
}

/** GET (no session): what the phone needs to show before anyone signs in. Nothing secret. */
export function handleConfig(): Response {
  const google = googleEnabled() ? { webClientId: process.env.GOOGLE_CLIENT_ID! } : null;
  return json({
    server: "PennyWise",
    version: pkg.version,
    protocol: 1,
    signIn: { password: true, google: !!google, code: true },
    google,
  });
}

/** POST { email, password, deviceName } (no session): a device token for the right password. */
export async function handlePasswordSignIn(
  req: Request, db: Db,
  opts: { limiter?: RateLimiter; lockout?: RateLimiter; hasher?: PasswordHasher; now?: Date } = {},
): Promise<Response> {
  const now = opts.now ?? new Date();
  const limiter = opts.limiter ?? signInLimiter;
  const lockout = opts.lockout ?? passwordLockout;
  const limit = limiter.hit(clientIp(req), now.getTime());
  if (!limit.ok) return tooMany(limit.retryAfter);
  const b = await jsonBody(req);
  if (!b || typeof b.email !== "string" || typeof b.password !== "string") return err(400, "bad_request", "That isn't a sign-in request.");
  const email = b.email.trim().toLowerCase();
  const locked = lockout.peek(email, now.getTime());
  if (!locked.ok) return tooMany(locked.retryAfter);

  const hasher = opts.hasher ?? (await siteHasher());
  const wrong = () => {
    lockout.hit(email, now.getTime());
    return err(401, "sign_in_failed", "That email and password don't match an account on this site.");
  };
  if (b.password.length < MIN_PASSWORD || b.password.length > MAX_PASSWORD || email.length > 320) return wrong();
  const [row] = await db.select({ userId: s.user.id, hash: s.account.password }).from(s.user)
    .innerJoin(s.account, and(eq(s.account.userId, s.user.id), eq(s.account.providerId, "credential")))
    .where(eq(s.user.email, email)).limit(1);
  if (!row?.hash) {
    // As long as a real check, so the answer's timing doesn't tell whether the email has an account.
    await hasher.hash(b.password);
    return wrong();
  }
  if (!(await hasher.verify({ hash: row.hash, password: b.password }))) return wrong();
  lockout.clear(email);
  return deviceAnswer(db, row.userId, cleanName(b.deviceName), "password", now, phoneClaimOf(b));
}

/**
 * The user a confirmed Google account belongs to, the way the site's own Google sign-in finds
 * them: the Google account already linked, else the user with that email (linking Google to
 * them, as the site does). Null when neither: no account is made here.
 */
export async function userForGoogle(db: Db, sub: string, email: string, now = new Date()): Promise<string | null> {
  const [linked] = await db.select({ userId: s.account.userId }).from(s.account)
    .where(and(eq(s.account.providerId, "google"), eq(s.account.accountId, sub))).limit(1);
  if (linked) return linked.userId;
  const [byEmail] = await db.select({ id: s.user.id }).from(s.user).where(eq(s.user.email, email)).limit(1);
  if (!byEmail) return null;
  await db.insert(s.account).values({
    id: randomBytes(24).toString("base64url"), accountId: sub, providerId: "google", userId: byEmail.id, scope: "openid,email,profile", createdAt: now, updatedAt: now,
  });
  return byEmail.id;
}

/** POST { idToken, deviceName } (no session): a device token for a Google account that has a user here. */
export async function handleGoogleSignIn(
  req: Request, db: Db,
  opts: { limiter?: RateLimiter; keys?: KeySource; now?: Date } = {},
): Promise<Response> {
  const now = opts.now ?? new Date();
  const limit = (opts.limiter ?? signInLimiter).hit(clientIp(req), now.getTime());
  if (!limit.ok) return tooMany(limit.retryAfter);
  if (!googleEnabled()) return err(404, "google_off", "This site doesn't have Google sign-in turned on. Use your email and password, or a pairing code.");
  const b = await jsonBody(req);
  if (!b || typeof b.idToken !== "string") return err(400, "bad_request", "That isn't a Google sign-in request.");
  let checked;
  try {
    checked = await verifyGoogleIdToken(b.idToken, googleAudiences(), opts.keys ?? keys(), now);
  } catch {
    return err(503, "google_unavailable", "Couldn't reach Google to check the sign-in. Try again in a minute.", { "Retry-After": "60" });
  }
  if (!checked.ok) {
    return checked.reason === "email"
      ? err(401, "google_email_unverified", "Google hasn't confirmed this account's email address, so it can't sign in here.")
      : err(401, "google_token_invalid", "Google's sign-in didn't check out. Try again.");
  }
  const userId = await userForGoogle(db, checked.claims.sub, checked.claims.email, now);
  if (!userId) return err(403, "needs_invite", "There's no account for this Google address on this site. Sign up on the website with an invite first.");
  return deviceAnswer(db, userId, cleanName(b.deviceName), "google", now, phoneClaimOf(b));
}
