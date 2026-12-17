import "server-only";
import type { SignedIn } from "../auth";
import type { Db } from "../db";
import { readCapped } from "../import/handler";
import { type AccountFacts, type Device, type DeviceResult, type PhoneClaim, authDevice, createPairCode, pairDevice, phoneClaimOf, revokeDevice } from "./devices";
import { CursorAhead, DEFAULT_PULL, DeviceGone, MAX_CHANGES, MAX_PULL, MAX_PUSH_BYTES, pull, push, status } from "./sync";

/**
 * The sync routes as plain functions of the request and the database, so tests can call them.
 * Phone-facing answers are `{ error, message }` with a stable `error` code
 * (docs/sync-protocol.md, "Errors"); the site's own routes keep the site's `{ error }` text.
 */

export const NO_STORE = { "Cache-Control": "no-store" };
export const json = (body: unknown, status = 200, headers: Record<string, string> = {}) =>
  Response.json(body, { status, headers: { ...NO_STORE, ...headers } });
export const err = (status: number, error: string, message: string, headers: Record<string, string> = {}) => json({ error, message }, status, headers);
const unauthorized = () => err(401, "unauthorized", "This phone isn't paired any more. Pair it again from the website.", { "WWW-Authenticate": "Bearer" });
/** A phone another one replaced: a 401 like any other (older apps stop syncing on it), with who took over. */
export const replacedAnswer = (by: string) =>
  json({ error: "replaced", message: `The account is signed in on ${by} now. This phone keeps its data and no longer syncs.`, by }, 401, { "WWW-Authenticate": "Bearer" });

/** The device a call's token opens, or the 401 to answer (`replaced` when another phone took over). */
export async function bearerDevice(req: Request, db: Db, now: Date): Promise<Device | Response> {
  const d = await authDevice(db, req.headers.get("authorization"), now, req.headers.get("x-phone-key"));
  if ("id" in d) return d;
  return d.reason === "replaced" ? replacedAnswer(d.by) : unauthorized();
}

/** Counts attempts per key in a sliding window. In memory: one server process. */
export class RateLimiter {
  private hits = new Map<string, number[]>();
  constructor(readonly max: number, readonly windowMs: number) {}
  /** Records an attempt; false once [key] is over the limit (and how many seconds until it isn't). */
  hit(key: string, now = Date.now()): { ok: boolean; retryAfter: number } {
    if (this.hits.size > 10_000) for (const [k, v] of this.hits) if (v[v.length - 1]! <= now - this.windowMs) this.hits.delete(k);
    const recent = (this.hits.get(key) ?? []).filter((t) => t > now - this.windowMs);
    if (recent.length >= this.max) {
      this.hits.set(key, recent);
      return { ok: false, retryAfter: Math.ceil((recent[0]! + this.windowMs - now) / 1000) };
    }
    recent.push(now);
    this.hits.set(key, recent);
    return { ok: true, retryAfter: 0 };
  }
  /** Like [hit] without recording anything: whether [key] is over the limit now. */
  peek(key: string, now = Date.now()): { ok: boolean; retryAfter: number } {
    const recent = (this.hits.get(key) ?? []).filter((t) => t > now - this.windowMs);
    return recent.length >= this.max ? { ok: false, retryAfter: Math.ceil((recent[0]! + this.windowMs - now) / 1000) } : { ok: true, retryAfter: 0 };
  }
  /** Forgets [key]'s attempts (a right password clears the wrong ones before it). */
  clear(key: string) { this.hits.delete(key); }
}

/** Pairing attempts per IP: 10 in 15 minutes. */
export const pairLimiter = new RateLimiter(10, 15 * 60_000);

/**
 * The caller's address. Behind the site's reverse proxy, the last X-Forwarded-For entry is the
 * one the proxy saw (earlier entries come from the client and can be made up).
 */
export function clientIp(req: Request): string {
  const forwarded = req.headers.get("x-forwarded-for");
  const last = forwarded?.split(",").map((x) => x.trim()).filter(Boolean).at(-1);
  return last || req.headers.get("x-real-ip")?.trim() || "unknown";
}

/** The body as text: null past [max], undefined when it isn't UTF-8. */
export async function body(req: Request, max: number): Promise<string | null | undefined> {
  try { return await readCapped(req, max); } catch { return undefined; }
}

export const cleanName = (v: unknown) => {
  const name = typeof v === "string" ? v.replaceAll("\0", "").toWellFormed().replace(/\s+/g, " ").trim().slice(0, 60) : "";
  return name || "Phone";
};


/**
 * The answer to a refused sign-in or pairing (docs/sync-protocol.md, "One phone"), or null when
 * [r] wasn't refused for the phone rule. An app too old to send a phone key can't take over: it
 * gets `too_many_devices`, which it already explains as "remove a phone on the website first".
 */
export function phoneRefusal(r: DeviceResult, claim: PhoneClaim): Response | null {
  if (r.ok) return null;
  const facts = (f: AccountFacts) => ({ lastPhone: f.lastPhone, firstPhone: f.firstPhone, foreignImport: f.foreignImport, accountEmpty: f.accountEmpty, accountTransactions: f.accountTransactions, mode: f.mode });
  if (r.reason === "phone-in-use") {
    const name = r.phone.name;
    if (!claim.phoneKey) {
      return err(409, "too_many_devices", `This account is signed in on ${name}. Update Kharcha Paani on this phone to move the account here, or sign ${name} out on the website (Settings → Phone) first.`);
    }
    return json({
      error: "phone_in_use", message: `This account is signed in on ${name}. Continuing signs ${name} out; it keeps its copy of the data.`,
      phone: r.phone, others: r.others, ...facts(r),
    }, 409);
  }
  if (r.reason === "replaces-phone-data") {
    return json({ error: "replaces_phone_data", message: "This phone's transactions would be replaced by the account's. Continue to save a backup of them and go on.", ...facts(r) }, 409);
  }
  if (r.reason === "too-many-devices") return err(409, "too_many_devices", "This account has too many phones signed in. Remove one on the website first (Settings → Phone).");
  return null;
}

/** A device token and what the account looks like, for a phone that signed in or paired. */
export const deviceBody = (r: Extract<DeviceResult, { ok: true }>) =>
  ({ deviceId: r.deviceId, token: r.token, lastPhone: r.lastPhone, firstPhone: r.firstPhone, foreignImport: r.foreignImport, accountEmpty: r.accountEmpty, accountTransactions: r.accountTransactions, mode: r.mode, replaced: r.replaced });
/** POST { code, deviceName } (no session): pairs a phone, answering its device id and token. */
export async function handlePair(req: Request, db: Db, limiter = pairLimiter, now = new Date()): Promise<Response> {
  const limit = limiter.hit(clientIp(req), now.getTime());
  if (!limit.ok) return err(429, "rate_limited", "Too many tries. Wait a few minutes and try again.", { "Retry-After": String(limit.retryAfter) });
  let b: unknown = null;
  try { b = JSON.parse((await body(req, 4096)) ?? ""); } catch { /* below */ }
  if (typeof b !== "object" || b === null || Array.isArray(b)) return err(400, "bad_request", "That isn't a pairing request.");
  const claim = phoneClaimOf(b as Record<string, unknown>);
  const r = await pairDevice(db, (b as { code?: unknown }).code, cleanName((b as { deviceName?: unknown }).deviceName), now, claim);
  if (!r.ok) {
    return r.reason === "code"
      ? err(400, "code_invalid", "That code is wrong or has expired. Make a new one on the website.")
      : phoneRefusal(r, claim)!;
  }
  return json(deviceBody(r));
}

const device = bearerDevice;

const BATCH_ID = /^[A-Za-z0-9._:-]{1,100}$/;

/** POST { batchId, changes, clientTime?, appVersion?, databaseVersion? }: a batch of the phone's changes. */
export async function handlePush(req: Request, db: Db, now = new Date()): Promise<Response> {
  const d = await device(req, db, now);
  if (d instanceof Response) return d;
  const text = await body(req, MAX_PUSH_BYTES);
  if (text === undefined) return err(400, "bad_request", "The body isn't UTF-8 JSON.");
  if (text === null) return err(413, "too_large", `A batch can be at most ${MAX_PUSH_BYTES / 1024 / 1024} MB. Send fewer changes at a time.`);
  let batch: Record<string, unknown>;
  try { batch = JSON.parse(text) as Record<string, unknown>; } catch { return err(400, "bad_request", "The body isn't JSON."); }
  if (typeof batch !== "object" || batch === null || Array.isArray(batch)) return err(400, "bad_request", "The body isn't a batch.");
  if (typeof batch.batchId !== "string" || !BATCH_ID.test(batch.batchId)) return err(400, "bad_batch_id", "batchId must be 1–100 letters, digits or . _ : -");
  if (!Array.isArray(batch.changes)) return err(400, "bad_request", "changes must be a list.");
  if (batch.changes.length > MAX_CHANGES) return err(413, "too_many_changes", `A batch can hold at most ${MAX_CHANGES} changes.`);
  try {
    const answer = await push(db, d, batch.batchId, batch.changes, { clientTime: batch.clientTime, appVersion: batch.appVersion, databaseVersion: batch.databaseVersion }, now, batch.seenRev);
    return json(answer);
  } catch (e) {
    // Another phone took over while this call waited for the lock: nothing of it was written.
    if (e instanceof DeviceGone) return bearerDevice(req, db, now).then((r) => (r instanceof Response ? r : unauthorized()));
    throw e;
  }
}

/** GET ?since=<rev>&limit=<n>&includeOwn=1: changes after a rev, oldest first. */
export async function handlePull(req: Request, db: Db, now = new Date()): Promise<Response> {
  const d = await device(req, db, now);
  if (d instanceof Response) return d;
  const q = new URL(req.url).searchParams;
  const sinceText = q.get("since") ?? "0";
  const since = /^\d{1,15}$/.test(sinceText) ? Number(sinceText) : NaN;
  if (Number.isNaN(since)) return err(400, "bad_since", "since must be a rev: a whole number, 0 or more.");
  const limitText = q.get("limit");
  const limit = limitText === null ? DEFAULT_PULL : /^\d{1,6}$/.test(limitText) ? Math.min(Math.max(Number(limitText), 1), MAX_PULL) : NaN;
  if (Number.isNaN(limit)) return err(400, "bad_limit", `limit must be a whole number from 1 to ${MAX_PULL}.`);
  const includeOwn = q.get("includeOwn") === "1" || q.get("includeOwn") === "true";
  try {
    return json(await pull(db, d, since, limit, includeOwn));
  } catch (e) {
    if (e instanceof CursorAhead) return err(409, "cursor_ahead", "since is past the server's latest rev. Pull again from 0.");
    throw e;
  }
}

/** GET: the server's rev, this device, and row counts per table. */
export async function handleStatus(req: Request, db: Db, now = new Date()): Promise<Response> {
  const d = await device(req, db, now);
  if (d instanceof Response) return d;
  return json(await status(db, d));
}

/** POST (the phone's own token): the phone unpairs itself; its token stops working at once. */
export async function handleUnpair(req: Request, db: Db, now = new Date()): Promise<Response> {
  const d = await device(req, db, now);
  if (d instanceof Response) return d;
  await revokeDevice(db, d.userId, d.id, now);
  return json({ ok: true });
}

// ── The site's own routes (signed in, with the site's header) ──────────────────

export const fail = (status: number, error: string) => json({ error }, status);
export function guard(req: Request, user: SignedIn | null): Response | null {
  if (!user) return fail(401, "Sign in first.");
  if (req.headers.get("x-pennywise") !== "1") return fail(403, "Not allowed.");
  return null;
}

const siteUrl = () => (process.env.BETTER_AUTH_URL ?? "http://localhost:3400").replace(/\/+$/, "");

/** POST: a pairing code for the signed-in user, with the site's address for the phone. */
export async function handleCreateCode(req: Request, db: Db, user: SignedIn | null, now = new Date()): Promise<Response> {
  const refused = guard(req, user);
  if (refused) return refused;
  const { code, expiresAt } = await createPairCode(db, user!.id, now);
  return json({ code, expiresAt: expiresAt.toISOString(), url: siteUrl() });
}

/** DELETE: unpairs one of the signed-in user's phones. */
export async function handleRevokeDevice(req: Request, db: Db, user: SignedIn | null, id: string, now = new Date()): Promise<Response> {
  const refused = guard(req, user);
  if (refused) return refused;
  return (await revokeDevice(db, user!.id, id, now)) ? json({ ok: true }) : fail(404, "That phone isn't paired.");
}
