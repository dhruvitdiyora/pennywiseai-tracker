import "server-only";
import { eq, max } from "drizzle-orm";
import type { SignedIn } from "../auth";
import type { Db } from "../db";
import * as s from "../db/schema";
import { readCapped } from "../import/handler";
import { KINDS, activityList } from "./activity";
import { body, err, fail, guard, json } from "./api";
import { deviceFromToken } from "./devices";
import { syncIdOf } from "./tables";
import { redoActivity, undoActivity } from "./undo";
import { EditError, localNow } from "./web";

/**
 * The activity log's routes (docs/sync-protocol.md, "Activity"): the phone's, with its device token
 * and the phone-facing `{ error, message }` answers, and the site's Undo and Redo (signed in, with
 * the site's header).
 */

export const MAX_ACTIVITY_PAGE = 100;
const MAX_BODY = 16 * 1024;

const unauthorized = () => err(401, "unauthorized", "This phone isn't paired any more. Pair it again from the website.", { "WWW-Authenticate": "Bearer" });
const entryId = (v: string) => (/^\d{1,15}$/.test(v) ? Number(v) : NaN);

/** GET ?before=&limit=&device=&kind=&hideSms=&tbl=&syncId=: the log, newest first. */
export async function handleActivity(req: Request, db: Db, now = new Date()): Promise<Response> {
  const d = await deviceFromToken(db, req.headers.get("authorization"), now);
  if (!d) return unauthorized();
  const q = new URL(req.url).searchParams;
  const whole = (name: string, digits: number) => {
    const v = q.get(name);
    return v === null || v === "" ? null : new RegExp(`^\\d{1,${digits}}$`).test(v) ? Number(v) : NaN;
  };
  const before = whole("before", 15);
  if (Number.isNaN(before)) return err(400, "bad_before", "before must be an entry id: a whole number.");
  const limit = whole("limit", 6);
  if (Number.isNaN(limit)) return err(400, "bad_limit", `limit must be a whole number from 1 to ${MAX_ACTIVITY_PAGE}.`);
  const kind = q.get("kind");
  if (kind && !(KINDS as readonly string[]).includes(kind)) return err(400, "bad_kind", `kind must be one of ${KINDS.join(", ")}.`);
  const syncIdText = q.get("syncId");
  const syncId = syncIdText ? syncIdOf(syncIdText) : null;
  if (syncIdText && !syncId) return err(400, "bad_sync_id", "syncId must be a UUID.");
  const device = q.get("device");
  const page = await activityList(db, d.userId, {
    before, limit: Math.min(Math.max(limit ?? 50, 1), MAX_ACTIVITY_PAGE), device: device ? device.slice(0, 100) : null,
    kind: kind as (typeof KINDS)[number] | null, hideSms: q.get("hideSms") === "1" || q.get("hideSms") === "true",
    tbl: q.get("tbl")?.slice(0, 60) || null, syncId,
  }, now);
  return json(page);
}

/** POST /api/sync/activity/<id>/undo or /redo { clientTime? }: answers the entry the undo made and the user's latest rev. */
export async function handleActivityAct(req: Request, db: Db, id: string, act: "undo" | "redo", now = new Date()): Promise<Response> {
  const d = await deviceFromToken(db, req.headers.get("authorization"), now);
  if (!d) return unauthorized();
  const text = await body(req, MAX_BODY);
  if (text === undefined || text === null) return err(400, "bad_request", "The body isn't UTF-8 JSON of at most 16 KB.");
  let b: Record<string, unknown> = {};
  if (text.trim()) {
    try { b = JSON.parse(text) as Record<string, unknown>; } catch { return err(400, "bad_request", "The body isn't JSON."); }
    if (typeof b !== "object" || b === null || Array.isArray(b)) return err(400, "bad_request", "The body isn't an object.");
  }
  const n = entryId(id);
  if (Number.isNaN(n)) return err(404, "not_found", "That entry isn't in your activity.");
  try {
    const by = { deviceId: d.id, deviceName: d.name };
    const entry = await (act === "undo" ? undoActivity : redoActivity)(db, d.userId, n, localNow(b.clientTime, now), now, by);
    const [{ rev }] = (await db.select({ rev: max(s.syncRows.rev) }).from(s.syncRows).where(eq(s.syncRows.userId, d.userId))) as [{ rev: number | null }];
    return json({ entry, rev: rev ?? 0 });
  } catch (e) {
    if (e instanceof EditError) return e.status === 404 ? err(404, "not_found", e.message) : err(409, "undo_refused", e.message);
    throw e;
  }
}

/** The site's POST /api/edits/activity/<id>/undo or /redo { localNow }. */
export async function handleSiteActivityAct(req: Request, db: Db, user: SignedIn | null, id: string, act: "undo" | "redo", now = new Date()): Promise<Response> {
  const refused = guard(req, user);
  if (refused) return refused;
  let b: Record<string, unknown> = {};
  try { b = JSON.parse((await readCapped(req, MAX_BODY)) || "{}") as Record<string, unknown>; } catch { return fail(400, "That isn't an edit."); }
  const n = entryId(id);
  if (Number.isNaN(n)) return fail(404, "That entry isn't in your activity any more. Reload the page.");
  try {
    const entry = await (act === "undo" ? undoActivity : redoActivity)(db, user!.id, n, localNow(b?.localNow, now), now);
    return json({ entry });
  } catch (e) {
    if (e instanceof EditError) return fail(e.status, e.message);
    throw e;
  }
}
