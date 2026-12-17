import "server-only";
import { createHash, randomBytes, randomInt, randomUUID } from "node:crypto";
import { and, asc, count, desc, eq, gt, inArray, isNull, lt, notInArray, sql } from "drizzle-orm";
import { recordTakeover } from "./activity";
import type { Db } from "../db";
import * as s from "../db/schema";
import type { Tx } from "../import/store";

/** How long a pairing code works, and how many a user can have working at once. */
export const CODE_MINUTES = 10;
export const MAX_ACTIVE_CODES = 3;
/** Paired (not revoked) phones per user. */
export const MAX_DEVICES = 10;
/** No look-alike characters: no 0/O, 1/I/L, and no U (reads as V). */
export const CODE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ";
export const CODE_LENGTH = 8;

const sha256 = (v: string) => createHash("sha256").update(v).digest("hex");

/** Every write to a user's sync rows (and pairing, and import) runs under this, one at a time per user. */
export async function lockUserSync(tx: Tx, userId: string) {
  await tx.execute(sql`select pg_advisory_xact_lock(7343, hashtext(${userId}))`);
}

/** A code as typed: upper case, spaces and dashes dropped. Null when it can't be one. */
export function normalizeCode(v: unknown): string | null {
  if (typeof v !== "string") return null;
  const c = v.toUpperCase().replace(/[\s-]/g, "");
  if (c.length !== CODE_LENGTH) return null;
  for (const ch of c) if (!CODE_ALPHABET.includes(ch)) return null;
  return c;
}

/** A new pairing code for this user. The oldest working ones stop working past [MAX_ACTIVE_CODES]. */
export async function createPairCode(db: Db, userId: string, now = new Date()) {
  const code = Array.from({ length: CODE_LENGTH }, () => CODE_ALPHABET[randomInt(CODE_ALPHABET.length)]).join("");
  const expiresAt = new Date(now.getTime() + CODE_MINUTES * 60_000);
  await db.transaction(async (tx) => {
    // Codes past use are no use to anyone: clear this user's old ones.
    await tx.delete(s.syncPairCodes).where(and(eq(s.syncPairCodes.userId, userId), lt(s.syncPairCodes.expiresAt, now)));
    const active = await tx.select({ id: s.syncPairCodes.id }).from(s.syncPairCodes)
      .where(and(eq(s.syncPairCodes.userId, userId), isNull(s.syncPairCodes.usedAt), gt(s.syncPairCodes.expiresAt, now)))
      .orderBy(desc(s.syncPairCodes.createdAt));
    const stale = active.slice(MAX_ACTIVE_CODES - 1).map((r) => r.id);
    if (stale.length) await tx.delete(s.syncPairCodes).where(inArray(s.syncPairCodes.id, stale));
    await tx.insert(s.syncPairCodes).values({ id: randomBytes(12).toString("base64url"), userId, codeHash: sha256(code), createdAt: now, expiresAt });
  });
  return { code, expiresAt };
}

/** How a phone got its device token. */
export type SignInMethod = "code" | "password" | "google";

/** What a phone says about itself when it signs in (docs/sync-protocol.md, "One phone"). All optional: an older app sends none. */
export interface PhoneClaim {
  /** The random id the app made once for this install; null from an older app. */
  phoneKey: string | null;
  /** The person agreed: sign the other phone out, and replace this phone's data when that is what happens. */
  takeOver: boolean;
  /** How many transactions this phone holds now (0 when not said). */
  phoneTransactions: number;
  /** The phone holds things of its own besides transactions (accounts, loans, people, its trash…): replacing them asks first too. */
  phoneHasData: boolean;
  /**
   * Its oldest transactions (live or in the trash) as (id, sha256 of the hash without its DELETED_ /
   * MERGED_ prefixes), so the site can tell an import of this phone's own backup ([sameAsImport]).
   * Null when not sent (an older app) or not well formed.
   */
  phoneSample: SampleItem[] | null;
}
/** One sampled transaction: its local id and the sha256 (hex) of its normalised hash. Never the hash itself. */
export interface SampleItem { id: number; h: string }
/** At most this many sampled transactions are read. */
export const SAMPLE_MAX = 50;
export const NO_CLAIM: PhoneClaim = { phoneKey: null, takeOver: false, phoneTransactions: 0, phoneHasData: false, phoneSample: null };

/** [v] as a sample: an array of at most [SAMPLE_MAX] { id, h } with distinct positive ids; anything else is none. */
export function sampleOf(v: unknown): SampleItem[] | null {
  if (!Array.isArray(v) || v.length > SAMPLE_MAX) return null;
  const out: SampleItem[] = [];
  const ids = new Set<number>();
  for (const x of v) {
    const id = (x as { id?: unknown })?.id;
    const h = (x as { h?: unknown })?.h;
    if (typeof id !== "number" || !Number.isSafeInteger(id) || id <= 0 || ids.has(id) || typeof h !== "string" || !/^[0-9a-f]{64}$/.test(h)) return null;
    ids.add(id);
    out.push({ id, h });
  }
  return out;
}

/** A transaction hash without the prefixes a delete (DELETED_<id>_) or a merged restore (MERGED_) puts on it, as the phone samples it. */
export function plainHash(hash: string): string {
  let h = hash;
  for (;;) {
    const next = h.replace(/^DELETED_\d+_/, "").replace(/^MERGED_/, "");
    if (next === h) return h;
    h = next;
  }
}

/** A phone key as sent: 16–64 letters, digits, `-` or `_`; anything else counts as none. */
export const phoneKeyOf = (v: unknown): string | null => (typeof v === "string" && /^[A-Za-z0-9_-]{16,64}$/.test(v) ? v : null);

/** The sign-in body's phone fields, checked. */
export function phoneClaimOf(b: Record<string, unknown>): PhoneClaim {
  const n = b.phoneTransactions;
  const phoneKey = phoneKeyOf(b.phoneKey);
  return {
    phoneKey,
    // Only an app that knows the phone rule (it sends its key) can take over.
    takeOver: phoneKey !== null && b.takeOver === true,
    phoneTransactions: typeof n === "number" && Number.isSafeInteger(n) && n > 0 ? n : 0,
    phoneHasData: b.phoneHasData === true,
    phoneSample: sampleOf(b.phoneSample),
  };
}

/**
 * Whether the account's imported transactions are this phone's own (an import of its backup), told
 * by content: of the sampled ids the import also holds, at least 80% carry the same hash, and at
 * least min(3, sample size) do. Ids alone mean nothing (another phone numbers its rows from 1 too),
 * but a hash is made from the SMS or from the amount, merchant and time typed, so another phone's
 * row with the same id almost never has it. A row edited since keeps its hash; one deleted since is
 * compared without its DELETED_ prefix; one gone for good is simply not sampled (the phone samples
 * the rows it still has, oldest first, and ids are never reused, so those were there when the
 * backup was made). The 20% slack covers rows changed by a restore or a merge in between; the floor
 * of 3 keeps one shared SMS from deciding. No sample, or no overlap: not recognised.
 */
export async function sameAsImport(tx: Tx, userId: string, sample: SampleItem[] | null): Promise<boolean> {
  if (!sample || sample.length === 0) return false;
  const r = s.syncRows;
  const rows = await tx.select({ id: sql<string>`${r.data}->>'id'`, hash: sql<string | null>`${r.data}->>'transactionHash'` }).from(r)
    .where(and(eq(r.userId, userId), eq(r.tbl, "transactions"), isNull(r.deviceId), sql`${r.data} is not null`,
      inArray(sql`${r.data}->>'id'`, sample.map((x) => String(x.id)))));
  const imported = new Map(rows.filter((x) => x.hash != null).map((x) => [Number(x.id), sha256(plainHash(x.hash!))]));
  const overlap = sample.filter((x) => imported.has(x.id));
  const matches = overlap.filter((x) => imported.get(x.id) === x.h).length;
  return overlap.length > 0 && matches >= Math.min(3, sample.length) && matches * 5 >= overlap.length * 4;
}

/**
 * What signing in does to the phone's data: `merge` (as before: it was the account's last phone,
 * no phone has sent the account anything yet, or the account holds nothing yet, so its rows go up
 * and meet the account's) or `replace` (a phone after a different one: it takes the account's data
 * and its own goes to a backup file first).
 */
export type PhoneMode = "merge" | "replace";

/** What the account looks like to a phone signing in. Said only after the credentials are right. */
export interface AccountFacts {
  /** This phone (same key) was the account's last phone to send anything, and nobody sent anything since. */
  lastPhone: boolean;
  /** No phone has sent the account anything yet (it was filled by an import or on the website, or not at all). */
  firstPhone: boolean;
  /**
   * First phone, but the account holds an import this phone wasn't recognised in ([sameAsImport]):
   * it takes the account's data (`replace`) instead of matching its rows by id with another phone's.
   */
  foreignImport: boolean;
  /** The account holds nothing but the app's defaults (categories, profiles, settings). */
  accountEmpty: boolean;
  /** Live transactions on the account. */
  accountTransactions: number;
  mode: PhoneMode;
}

/** The phone signed in now, when another is: its name and when it last called. */
export interface OtherPhone { name: string; lastSyncedAt: string | null }

export type DeviceResult =
  | ({ ok: true; deviceId: string; token: string; userId: string; replaced: string[] } & AccountFacts)
  | { ok: false; reason: "too-many-devices" }
  /** Another phone is signed in and the person hasn't agreed to sign it out. */
  | ({ ok: false; reason: "phone-in-use"; phone: OtherPhone; others: number } & AccountFacts)
  /** No other phone, but this phone's own transactions would be replaced and the person hasn't agreed yet. */
  | ({ ok: false; reason: "replaces-phone-data" } & AccountFacts);
export type PairResult = DeviceResult | { ok: false; reason: "code" };

/** A device token: "pws_" and 32 random bytes. Shown to the phone once; only its sha256 is kept. */
const newToken = () => `pws_${randomBytes(32).toString("base64url")}`;

/** Tables a new account (or a new install) holds before anyone adds anything. */
const DEFAULT_TABLES = ["categories", "profiles", "preferences"];

/** [AccountFacts] for the phone that sends [claim], read under the user's lock. */
export async function accountFacts(tx: Tx, userId: string, claim: PhoneClaim): Promise<AccountFacts> {
  const phoneKey = claim.phoneKey;
  // The last device that sent anything: a phone that replaced its data sends only after the replace
  // is done, so a device that never pushed changed nothing on the account.
  const [last] = await tx.select({ phoneKey: s.syncDevices.phoneKey }).from(s.syncDevices)
    .where(and(eq(s.syncDevices.userId, userId), gt(s.syncDevices.lastPushRev, 0)))
    .orderBy(desc(s.syncDevices.createdAt)).limit(1);
  const lastPhone = phoneKey !== null && last?.phoneKey === phoneKey;
  const [data] = await tx.select({ one: sql<number>`1` }).from(s.syncRows)
    .where(and(eq(s.syncRows.userId, userId), notInArray(s.syncRows.tbl, DEFAULT_TABLES))).limit(1);
  const [{ n }] = (await tx.select({ n: count() }).from(s.syncRows)
    .where(and(eq(s.syncRows.userId, userId), eq(s.syncRows.tbl, "transactions"), eq(s.syncRows.deleted, false),
      sql`coalesce((${s.syncRows.data}->>'isDeleted')::boolean, false) = false`))) as [{ n: number }];
  const accountEmpty = !data;
  // No phone before this one: there is no other phone's data it must follow. It merges when that is
  // safe: the account was filled only on the website, this phone holds nothing of its own (said by an
  // app that knows the rule), or the import is of this phone's own backup. A merge matches rows by
  // local id, so another phone's import would overwrite and trash this phone's unrelated rows.
  const firstPhone = !last;
  let foreignImport = false;
  if (firstPhone && !lastPhone && !accountEmpty) {
    const [imported] = await tx.select({ one: sql<number>`1` }).from(s.syncRows)
      .where(and(eq(s.syncRows.userId, userId), isNull(s.syncRows.deviceId), eq(s.syncRows.changedAt, 0), notInArray(s.syncRows.tbl, DEFAULT_TABLES))).limit(1);
    const holdsNothing = claim.phoneKey !== null && claim.phoneTransactions === 0 && !claim.phoneHasData;
    foreignImport = !!imported && !holdsNothing && !(await sameAsImport(tx, userId, claim.phoneSample));
  }
  const merge = lastPhone || accountEmpty || (firstPhone && !foreignImport);
  return { lastPhone, firstPhone, foreignImport, accountEmpty, accountTransactions: n, mode: merge ? "merge" : "replace" };
}

/**
 * Makes a device (and its token) for [userId]: every way a phone gets a token (pairing code,
 * password, Google) ends here, under the user's sync lock. An account has one phone at a time
 * (docs/sync-protocol.md, "One phone"): with another phone signed in this answers `phone-in-use`
 * and changes nothing, unless [claim] takes over; then every other phone is signed out
 * (`replaced`) and the activity log says so. The same phone (same key) signing in again replaces
 * its own older device without asking. Accounts with several phones from before keep them until then.
 */
export async function addDevice(tx: Tx, userId: string, name: string, method: SignInMethod, now = new Date(), claim: PhoneClaim = NO_CLAIM): Promise<DeviceResult> {
  await lockUserSync(tx, userId);
  const active = await tx.select({ id: s.syncDevices.id, name: s.syncDevices.name, phoneKey: s.syncDevices.phoneKey, lastSeenAt: s.syncDevices.lastSeenAt })
    .from(s.syncDevices).where(and(eq(s.syncDevices.userId, userId), isNull(s.syncDevices.revokedAt)));
  const self = claim.phoneKey ? active.filter((d) => d.phoneKey === claim.phoneKey) : [];
  const others = active.filter((d) => !self.includes(d));
  const facts = await accountFacts(tx, userId, claim);
  if (others.length > 0 && !claim.takeOver) {
    const seen = (d: (typeof others)[number]) => d.lastSeenAt?.getTime() ?? 0;
    const latest = [...others].sort((a, b) => seen(b) - seen(a))[0]!;
    return { ok: false, reason: "phone-in-use", phone: { name: latest.name, lastSyncedAt: latest.lastSeenAt?.toISOString() ?? null }, others: others.length, ...facts };
  }
  // An app that doesn't say what it holds (no key) is asked too when it would meet another phone's import: never a silent overwrite.
  const mayHoldData = claim.phoneTransactions > 0 || claim.phoneHasData || (claim.phoneKey === null && facts.foreignImport);
  if (others.length === 0 && !claim.takeOver && facts.mode === "replace" && mayHoldData) {
    return { ok: false, reason: "replaces-phone-data", ...facts };
  }
  // A keyless sign-in can only get here with no other phone (it can't take over), so this stays for safety.
  if (active.length - self.length - (claim.takeOver ? others.length : 0) >= MAX_DEVICES) return { ok: false, reason: "too-many-devices" };
  const token = newToken();
  const deviceId = randomUUID();
  await tx.insert(s.syncDevices).values({ id: deviceId, userId, name, tokenHash: sha256(token), signInMethod: method, createdAt: now, phoneKey: claim.phoneKey });
  const gone = [...self, ...(claim.takeOver ? others : [])];
  if (gone.length) {
    await tx.update(s.syncDevices).set({ revokedAt: now, revokedReason: "replaced", revokedBy: deviceId })
      .where(and(eq(s.syncDevices.userId, userId), inArray(s.syncDevices.id, gone.map((d) => d.id)), isNull(s.syncDevices.revokedAt)));
  }
  const replaced = claim.takeOver ? others.map((d) => d.name) : [];
  if (replaced.length) await recordTakeover(tx, userId, { deviceId, deviceName: name }, replaced, now);
  return { ok: true, deviceId, token, userId, replaced, ...facts };
}

/** A new device for a user who just signed in on the phone (password or Google). */
export function signInDevice(db: Db, userId: string, name: string, method: SignInMethod, now = new Date(), claim: PhoneClaim = NO_CLAIM): Promise<DeviceResult> {
  return db.transaction((tx) => addDevice(tx, userId, name, method, now, claim));
}

/** Thrown to roll a pairing back: the phone was refused, and its code must stay unused. */
class Refused extends Error {
  constructor(readonly result: PairResult) { super("refused"); }
}

/**
 * Uses a pairing code up and makes a device for its user. A wrong, used and expired code all
 * fail the same way. One statement claims the code, so two phones racing on it can't both win.
 * A refusal (another phone signed in) rolls back, so the code still works for the takeover.
 */
export async function pairDevice(db: Db, rawCode: unknown, name: string, now = new Date(), claim: PhoneClaim = NO_CLAIM): Promise<PairResult> {
  const code = normalizeCode(rawCode);
  if (!code) return { ok: false, reason: "code" };
  try {
    return await db.transaction(async (tx) => {
      const [claimed] = await tx.update(s.syncPairCodes).set({ usedAt: now })
        .where(and(eq(s.syncPairCodes.codeHash, sha256(code)), isNull(s.syncPairCodes.usedAt), gt(s.syncPairCodes.expiresAt, now)))
        .returning({ userId: s.syncPairCodes.userId });
      if (!claimed) return { ok: false, reason: "code" } as const;
      const r = await addDevice(tx, claimed.userId, name, "code", now, claim);
      if (!r.ok) throw new Refused(r);
      return r;
    });
  } catch (e) {
    if (e instanceof Refused) return e.result;
    throw e;
  }
}

export type Device = typeof s.syncDevices.$inferSelect;

/** Why a token doesn't open anything: unknown or unpaired, or replaced by another phone (named). */
export type Refusal = { reason: "unauthorized" } | { reason: "replaced"; by: string };

const TOKEN = /^Bearer (pws_[A-Za-z0-9_-]{43})$/;

/**
 * The device a bearer token belongs to, or why not. [phoneKeyHeader]: the `X-Phone-Key` an updated
 * app sends on every call; it fills in the key of a device an older version of the app made.
 */
export async function authDevice(db: Db, header: string | null, now = new Date(), phoneKeyHeader: string | null = null): Promise<Device | Refusal> {
  const m = TOKEN.exec(header?.trim() ?? "");
  if (!m) return { reason: "unauthorized" };
  const [device] = await db.select().from(s.syncDevices).where(eq(s.syncDevices.tokenHash, sha256(m[1]!))).limit(1);
  if (!device) return { reason: "unauthorized" };
  if (device.revokedAt) {
    if (device.revokedReason !== "replaced" || !device.revokedBy) return { reason: "unauthorized" };
    const [by] = await db.select({ name: s.syncDevices.name }).from(s.syncDevices)
      .where(and(eq(s.syncDevices.id, device.revokedBy), eq(s.syncDevices.userId, device.userId))).limit(1);
    return { reason: "replaced", by: by?.name ?? "another phone" };
  }
  const key = phoneKeyOf(phoneKeyHeader);
  const fillKey = device.phoneKey === null && key !== null;
  // Written at most once a minute: every call would otherwise be a write.
  if (fillKey || !device.lastSeenAt || now.getTime() - device.lastSeenAt.getTime() > 60_000) {
    await db.update(s.syncDevices).set({ lastSeenAt: now, ...(fillKey ? { phoneKey: key } : {}) })
      .where(and(eq(s.syncDevices.id, device.id), isNull(s.syncDevices.revokedAt)));
    device.lastSeenAt = now;
    if (fillKey) device.phoneKey = key;
  }
  return device;
}

/** The device a bearer token belongs to; null when it's missing, wrong or revoked. */
export async function deviceFromToken(db: Db, header: string | null, now = new Date()): Promise<Device | null> {
  const d = await authDevice(db, header, now);
  return "id" in d ? d : null;
}

/** Inside the user's lock: whether [deviceId] still works (a takeover may have signed it out since its call began). */
export async function stillActive(tx: Tx, deviceId: string): Promise<boolean> {
  const [row] = await tx.select({ revokedAt: s.syncDevices.revokedAt }).from(s.syncDevices).where(eq(s.syncDevices.id, deviceId)).limit(1);
  return !!row && row.revokedAt === null;
}

/** This user's paired phones, oldest first. */
export function listDevices(db: Db, userId: string) {
  return db.select({ id: s.syncDevices.id, name: s.syncDevices.name, signInMethod: s.syncDevices.signInMethod, createdAt: s.syncDevices.createdAt, lastSeenAt: s.syncDevices.lastSeenAt })
    .from(s.syncDevices).where(and(eq(s.syncDevices.userId, userId), isNull(s.syncDevices.revokedAt))).orderBy(asc(s.syncDevices.createdAt));
}

/** Unpairs one of this user's phones: its token stops working at once. Returns whether one was. */
export async function revokeDevice(db: Db, userId: string, deviceId: string, now = new Date()) {
  const r = await db.update(s.syncDevices).set({ revokedAt: now, revokedReason: "unpaired" })
    .where(and(eq(s.syncDevices.id, deviceId), eq(s.syncDevices.userId, userId), isNull(s.syncDevices.revokedAt))).returning({ id: s.syncDevices.id });
  return r.length > 0;
}

/** Whether this user has a paired phone (then a backup file can't be imported). */
export async function hasPairedDevice(db: Db | Tx, userId: string) {
  const [row] = await db.select({ id: s.syncDevices.id }).from(s.syncDevices)
    .where(and(eq(s.syncDevices.userId, userId), isNull(s.syncDevices.revokedAt))).limit(1);
  return !!row;
}
