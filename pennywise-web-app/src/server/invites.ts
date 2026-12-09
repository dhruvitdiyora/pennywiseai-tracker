import "server-only";
import { createHash, randomBytes } from "node:crypto";
import { and, desc, eq, gt, isNull, sql } from "drizzle-orm";
import type { Db } from "./db";
import { invite } from "./db/schema";

/** How long a new invite link works, unless the admin picks otherwise. */
export const INVITE_DAYS = 7;
export const MAX_INVITE_DAYS = 30;
/** The invite token travels through Google's sign-in in this cookie (set on the invite page). */
export const INVITE_COOKIE = "pw_invite";
export const INVITE_HEADER = "x-invite-token";

const DAY = 24 * 60 * 60 * 1000;

/** Only the hash is stored: a database dump can't be turned back into working links. */
export const hashToken = (token: string) => createHash("sha256").update(token).digest("base64url");

/** A 32-byte random token, URL-safe (43 characters). */
const newToken = () => randomBytes(32).toString("base64url");
const looksLikeToken = (t: string | null | undefined): t is string => !!t && /^[A-Za-z0-9_-]{43}$/.test(t);

export async function createInvite(db: Db, createdBy: string, opts: { note?: string | null; days?: number } = {}, now = new Date()) {
  const days = Math.min(Math.max(Math.round(opts.days ?? INVITE_DAYS), 1), MAX_INVITE_DAYS);
  const token = newToken();
  const note = opts.note?.trim().slice(0, 100) || null;
  const [row] = await db.insert(invite).values({
    id: randomBytes(12).toString("base64url"), tokenHash: hashToken(token), note, createdBy, createdAt: now, expiresAt: new Date(now.getTime() + days * DAY),
  }).returning();
  return { token, invite: row! };
}

/** The invite this token opens, if it still can be used. Doesn't use it up. */
export async function usableInvite(db: Db, token: string | null | undefined, now = new Date()) {
  if (!looksLikeToken(token)) return null;
  const [row] = await db.select().from(invite)
    .where(and(eq(invite.tokenHash, hashToken(token)), isNull(invite.usedAt), isNull(invite.revokedAt), gt(invite.expiresAt, now))).limit(1);
  return row ?? null;
}

/**
 * Uses the invite up, or returns null when it can't be used. One statement, so two sign-ups
 * racing on one link can't both get it.
 */
export async function claimInvite(db: Db, token: string | null | undefined, now = new Date()) {
  if (!looksLikeToken(token)) return null;
  const [row] = await db.update(invite).set({ usedAt: now })
    .where(and(eq(invite.tokenHash, hashToken(token)), isNull(invite.usedAt), isNull(invite.revokedAt), gt(invite.expiresAt, now)))
    .returning({ id: invite.id });
  return row ?? null;
}

/** Records who signed up with a claimed invite. */
export async function markInviteUsedBy(db: Db, inviteId: string, userId: string) {
  await db.update(invite).set({ usedBy: userId }).where(eq(invite.id, inviteId));
}

/** Stops an unused invite from working. Returns whether one was revoked. */
export async function revokeInvite(db: Db, id: string, now = new Date()) {
  const r = await db.update(invite).set({ revokedAt: now })
    .where(and(eq(invite.id, id), isNull(invite.usedAt), isNull(invite.revokedAt))).returning({ id: invite.id });
  return r.length > 0;
}

export type InviteStatus = "active" | "used" | "revoked" | "expired";

export interface InviteItem {
  id: string;
  note: string | null;
  createdAt: Date;
  expiresAt: Date;
  status: InviteStatus;
  usedAt: Date | null;
  usedBy: string | null;
}

/** The newest invites first, with their state; used ones name who used it. */
export async function listInvites(db: Db, now = new Date(), limit = 50): Promise<InviteItem[]> {
  const rows = await db.select({
    id: invite.id, note: invite.note, createdAt: invite.createdAt, expiresAt: invite.expiresAt,
    usedAt: invite.usedAt, revokedAt: invite.revokedAt,
    usedBy: sql<string | null>`(select coalesce(nullif(u.name, ''), u.email) from "user" u where u.id = ${invite.usedBy})`,
  }).from(invite).orderBy(desc(invite.createdAt)).limit(limit);
  return rows.map((r) => ({
    id: r.id, note: r.note, createdAt: r.createdAt, expiresAt: r.expiresAt, usedAt: r.usedAt, usedBy: r.usedBy,
    status: r.usedAt ? "used" : r.revokedAt ? "revoked" : r.expiresAt <= now ? "expired" : "active",
  }));
}
