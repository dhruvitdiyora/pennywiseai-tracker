import "server-only";
import { createHash, randomBytes, randomInt, randomUUID } from "node:crypto";
import { and, asc, count, desc, eq, gt, inArray, isNull, lt, sql } from "drizzle-orm";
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

export type DeviceResult = { ok: true; deviceId: string; token: string; userId: string } | { ok: false; reason: "too-many-devices" };
export type PairResult = DeviceResult | { ok: false; reason: "code" };

/** A device token: "pws_" and 32 random bytes. Shown to the phone once; only its sha256 is kept. */
const newToken = () => `pws_${randomBytes(32).toString("base64url")}`;

/**
 * Makes a device (and its token) for [userId], unless they already have [MAX_DEVICES]. Every way
 * a phone gets a token (pairing code, password, Google) ends here, under the user's sync lock.
 */
export async function addDevice(tx: Tx, userId: string, name: string, method: SignInMethod, now = new Date()): Promise<DeviceResult> {
  await lockUserSync(tx, userId);
  const [{ n }] = (await tx.select({ n: count() }).from(s.syncDevices)
    .where(and(eq(s.syncDevices.userId, userId), isNull(s.syncDevices.revokedAt)))) as [{ n: number }];
  if (n >= MAX_DEVICES) return { ok: false, reason: "too-many-devices" };
  const token = newToken();
  const deviceId = randomUUID();
  await tx.insert(s.syncDevices).values({ id: deviceId, userId, name, tokenHash: sha256(token), signInMethod: method, createdAt: now });
  return { ok: true, deviceId, token, userId };
}

/** A new device for a user who just signed in on the phone (password or Google). */
export function signInDevice(db: Db, userId: string, name: string, method: SignInMethod, now = new Date()): Promise<DeviceResult> {
  return db.transaction((tx) => addDevice(tx, userId, name, method, now));
}

/**
 * Uses a pairing code up and makes a device for its user. A wrong, used and expired code all
 * fail the same way. One statement claims the code, so two phones racing on it can't both win.
 */
export async function pairDevice(db: Db, rawCode: unknown, name: string, now = new Date()): Promise<PairResult> {
  const code = normalizeCode(rawCode);
  if (!code) return { ok: false, reason: "code" };
  return db.transaction(async (tx) => {
    const [claimed] = await tx.update(s.syncPairCodes).set({ usedAt: now })
      .where(and(eq(s.syncPairCodes.codeHash, sha256(code)), isNull(s.syncPairCodes.usedAt), gt(s.syncPairCodes.expiresAt, now)))
      .returning({ userId: s.syncPairCodes.userId });
    if (!claimed) return { ok: false, reason: "code" } as const;
    return addDevice(tx, claimed.userId, name, "code", now);
  });
}

export type Device = typeof s.syncDevices.$inferSelect;

/** The device a bearer token belongs to; null when it's missing, wrong or revoked. */
export async function deviceFromToken(db: Db, header: string | null, now = new Date()): Promise<Device | null> {
  const m = /^Bearer (pws_[A-Za-z0-9_-]{43})$/.exec(header?.trim() ?? "");
  if (!m) return null;
  const [device] = await db.select().from(s.syncDevices)
    .where(and(eq(s.syncDevices.tokenHash, sha256(m[1]!)), isNull(s.syncDevices.revokedAt))).limit(1);
  if (!device) return null;
  // Written at most once a minute: every call would otherwise be a write.
  if (!device.lastSeenAt || now.getTime() - device.lastSeenAt.getTime() > 60_000) {
    await db.update(s.syncDevices).set({ lastSeenAt: now }).where(eq(s.syncDevices.id, device.id));
    device.lastSeenAt = now;
  }
  return device;
}

/** This user's paired phones, oldest first. */
export function listDevices(db: Db, userId: string) {
  return db.select({ id: s.syncDevices.id, name: s.syncDevices.name, signInMethod: s.syncDevices.signInMethod, createdAt: s.syncDevices.createdAt, lastSeenAt: s.syncDevices.lastSeenAt })
    .from(s.syncDevices).where(and(eq(s.syncDevices.userId, userId), isNull(s.syncDevices.revokedAt))).orderBy(asc(s.syncDevices.createdAt));
}

/** Unpairs one of this user's phones: its token stops working at once. Returns whether one was. */
export async function revokeDevice(db: Db, userId: string, deviceId: string, now = new Date()) {
  const r = await db.update(s.syncDevices).set({ revokedAt: now })
    .where(and(eq(s.syncDevices.id, deviceId), eq(s.syncDevices.userId, userId), isNull(s.syncDevices.revokedAt))).returning({ id: s.syncDevices.id });
  return r.length > 0;
}

/** Whether this user has a paired phone (then a backup file can't be imported). */
export async function hasPairedDevice(db: Db | Tx, userId: string) {
  const [row] = await db.select({ id: s.syncDevices.id }).from(s.syncDevices)
    .where(and(eq(s.syncDevices.userId, userId), isNull(s.syncDevices.revokedAt))).limit(1);
  return !!row;
}
