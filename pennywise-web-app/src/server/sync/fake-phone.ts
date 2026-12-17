import { randomUUID } from "node:crypto";
import type { Db } from "../db";
import { RateLimiter, handlePair, handlePull, handlePush, handleStatus, handleUnpair } from "./api";
import { createHash, randomBytes } from "node:crypto";
import * as s from "../db/schema";
import { createPairCode } from "./devices";
import { seedRows } from "./seed";

/**
 * A made-up phone for tests: it pairs, pushes, pulls and reads status through the real route
 * handlers, the way the Android client (phase 3) will. It keeps what it has pulled in [rows].
 */

export interface Change { tbl: string; syncId: string; op: "upsert" | "delete"; changedAt: number; data?: Record<string, unknown> }
export interface Answer<T = Record<string, unknown>> { status: number; body: T }

const BASE = "http://localhost";
const noLimit = () => new RateLimiter(1_000_000, 60_000);

/** A backup's rows as a phone's first sync sends them: each with the id an import would give it. */
export function backupChanges(root: unknown, changedAt: number): Change[] {
  return seedRows(root).map((r) => ({ tbl: r.tbl, syncId: r.syncId, op: "upsert", changedAt, data: r.data }));
}

export class FakePhone {
  deviceId = "";
  token = "";
  /** The pull cursor. */
  since = 0;
  /** What the phone holds from pulls: "tbl/syncId" → the row, or null once deleted. */
  rows = new Map<string, Record<string, unknown> | null>();

  constructor(readonly db: Db, readonly name = "Test phone") {}

  /**
   * Makes a code for [userId] the way Settings does, and pairs with it. When the account already
   * has a phone, it stands for an account that had several phones before one phone at a time
   * (docs/sync-protocol.md, "One phone"), which keep working: the device is made directly. So it is
   * when the account holds an import and this phone, which says nothing of what it holds, would be
   * asked first (the first phone and an import, one-phone.test.ts): these tests are about syncing.
   */
  static async paired(db: Db, userId: string, name?: string, now = new Date()) {
    const phone = new FakePhone(db, name);
    const { code } = await createPairCode(db, userId, now);
    const r = await phone.pair(code, now);
    if (r.status === 409 && (r.body.error === "too_many_devices" || r.body.foreignImport === true)) return FakePhone.fromBefore(db, userId, name, now);
    if (r.status !== 200) throw new Error(`pairing failed: ${JSON.stringify(r.body)}`);
    return phone;
  }

  /** A phone paired before an account had one phone at a time: made directly, as an older site did. */
  static async fromBefore(db: Db, userId: string, name?: string, now = new Date()) {
    const phone = new FakePhone(db, name);
    phone.token = `pws_${randomBytes(32).toString("base64url")}`;
    phone.deviceId = randomUUID();
    await db.insert(s.syncDevices).values({ id: phone.deviceId, userId, name: phone.name, tokenHash: createHash("sha256").update(phone.token).digest("hex"), createdAt: now });
    return phone;
  }

  async pair(code: string, now = new Date(), limiter = noLimit(), ip = "203.0.113.7"): Promise<Answer> {
    const res = await handlePair(new Request(`${BASE}/api/sync/pair`, {
      method: "POST", headers: { "Content-Type": "application/json", "X-Forwarded-For": ip }, body: JSON.stringify({ code, deviceName: this.name }),
    }), this.db, limiter, now);
    const body = (await res.json()) as Record<string, unknown>;
    if (res.status === 200) { this.deviceId = body.deviceId as string; this.token = body.token as string; }
    return { status: res.status, body };
  }

  private headers(): Record<string, string> {
    return { "Content-Type": "application/json", Authorization: `Bearer ${this.token}` };
  }

  /** One batch. A [batchId] can be given to retry one. */
  async push(changes: Change[] | unknown[], extra: Record<string, unknown> = {}, batchId: string = randomUUID(), now = new Date()): Promise<Answer> {
    const res = await handlePush(new Request(`${BASE}/api/sync/push`, {
      method: "POST", headers: this.headers(), body: JSON.stringify({ batchId, changes, ...extra }),
    }), this.db, now);
    return { status: res.status, body: (await res.json()) as Record<string, unknown> };
  }

  /** A first sync: every row of a backup, in batches of [size]. */
  async pushBackup(root: unknown, size = 200, changedAt = Date.now(), extra: Record<string, unknown> = {}) {
    const all = backupChanges(root, changedAt);
    const answers: Answer[] = [];
    for (let i = 0; i < all.length; i += size) answers.push(await this.push(all.slice(i, i + size), extra));
    return answers;
  }

  async pullOnce(limit?: number, includeOwn = false, since = this.since): Promise<Answer> {
    const q = new URLSearchParams({ since: String(since) });
    if (limit !== undefined) q.set("limit", String(limit));
    if (includeOwn) q.set("includeOwn", "1");
    const res = await handlePull(new Request(`${BASE}/api/sync/pull?${q}`, { headers: this.headers() }), this.db);
    return { status: res.status, body: (await res.json()) as Record<string, unknown> };
  }

  /** Pulls until there's nothing more, keeping each change; returns the pages' sizes. */
  async pullAll(limit?: number, includeOwn = false) {
    const pages: number[] = [];
    for (;;) {
      const r = await this.pullOnce(limit, includeOwn);
      if (r.status !== 200) throw new Error(`pull failed: ${JSON.stringify(r.body)}`);
      const body = r.body as { changes: (Change & { rev: number })[]; nextSince: number; hasMore: boolean };
      for (const c of body.changes) this.rows.set(`${c.tbl}/${c.syncId}`, c.op === "delete" ? null : c.data!);
      pages.push(body.changes.length);
      this.since = body.nextSince;
      if (!body.hasMore) return pages;
    }
  }

  async status(): Promise<Answer> {
    const res = await handleStatus(new Request(`${BASE}/api/sync/status`, { headers: this.headers() }), this.db);
    return { status: res.status, body: (await res.json()) as Record<string, unknown> };
  }

  /** The phone's own Unpair: its token stops working. */
  async unpair(): Promise<Answer> {
    const res = await handleUnpair(new Request(`${BASE}/api/sync/unpair`, { method: "POST", headers: this.headers() }), this.db);
    return { status: res.status, body: (await res.json()) as Record<string, unknown> };
  }
}
