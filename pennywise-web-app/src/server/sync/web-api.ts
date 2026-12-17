import "server-only";
import type { SignedIn } from "../auth";
import type { Db } from "../db";
import { readCapped } from "../import/handler";
import { fail, guard } from "./api";
import {
  EditError, addCategory, addTransaction, dismissConflict, editCategory, editTransaction, localNow, restoreTransaction,
  settleLoan, settlePerson, trashTransaction, useConflict,
} from "./web";
import { addAccount, startFresh } from "./start";

/**
 * The site's edit routes (/api/edits/…) as plain functions of the request, so tests can call
 * them. Signed in and with the site's `x-pennywise` header (the CSRF check, as for every route
 * of the site); each edit touches only the signed-in user's rows. Bodies are JSON with the
 * browser's local time in `localNow`.
 */

const MAX_BODY = 16 * 1024;

/** A page id: a phone id, or a site-made row's negative one. */
const pageId = (v: string) => (/^-?\d{1,16}$/.test(v) ? Number(v) : NaN);

async function run(req: Request, user: SignedIn | null, act: (userId: string, body: Record<string, unknown>, now: Date) => Promise<unknown>, now: Date) {
  const refused = guard(req, user);
  if (refused) return refused;
  let body: Record<string, unknown> = {};
  if (req.method !== "DELETE") {
    let parsed: unknown;
    try { parsed = JSON.parse((await readCapped(req, MAX_BODY)) ?? ""); } catch { /* below */ }
    if (typeof parsed !== "object" || parsed === null || Array.isArray(parsed)) return fail(400, "That isn't an edit.");
    body = parsed as Record<string, unknown>;
  }
  try {
    const result = await act(user!.id, body, now);
    return Response.json(result ?? { ok: true }, { headers: { "Cache-Control": "no-store" } });
  } catch (e) {
    if (e instanceof EditError) return fail(e.status, e.message);
    throw e;
  }
}

const withId = (id: string, then: (n: number) => Promise<unknown>) => {
  const n = pageId(id);
  if (Number.isNaN(n)) throw new EditError("That isn't there any more. Reload the page.", 404);
  return then(n);
};

/** POST /api/edits/start: an empty account begins here, without a phone or a backup. */
export const handleStart = (req: Request, db: Db, user: SignedIn | null, now = new Date()) =>
  run(req, user, (userId, body, at) => startFresh(db, userId, { currency: body.currency, timeZone: body.timeZone }, localNow(body.localNow, at), at), now);

/** POST /api/edits/accounts: a new account kept by hand. */
export const handleAddAccount = (req: Request, db: Db, user: SignedIn | null, now = new Date()) =>
  run(req, user, (userId, body, at) => addAccount(db, userId, {
    type: body.type, bankName: body.bankName, last4: body.last4, balance: body.balance, currency: body.currency,
  }, localNow(body.localNow, at), at), now);

/** POST /api/edits/transactions: a new transaction; answers the id the pages show it under. */
export const handleAddTransaction = (req: Request, db: Db, user: SignedIn | null, now = new Date()) =>
  run(req, user, (u, b, t) => addTransaction(db, u, b as never, localNow(b.localNow, t), t), now);

/** PATCH /api/edits/transactions/<id> { category?, description?, excludedFromAnalytics? }. */
export const handleEditTransaction = (req: Request, db: Db, user: SignedIn | null, id: string, now = new Date()) =>
  run(req, user, (u, b, t) => withId(id, (n) => editTransaction(db, u, n, b, localNow(b.localNow, t), t)), now);

/** POST /api/edits/transactions/<id>/trash. */
export const handleTrashTransaction = (req: Request, db: Db, user: SignedIn | null, id: string, now = new Date()) =>
  run(req, user, (u, b, t) => withId(id, (n) => trashTransaction(db, u, n, localNow(b.localNow, t), t)), now);

/** POST /api/edits/transactions/<id>/restore. */
export const handleRestoreTransaction = (req: Request, db: Db, user: SignedIn | null, id: string, now = new Date()) =>
  run(req, user, (u, b, t) => withId(id, (n) => restoreTransaction(db, u, n, localNow(b.localNow, t), t)), now);

/** POST /api/edits/people/settle { key }: Settle up with that person (every open loan). */
export const handleSettlePerson = (req: Request, db: Db, user: SignedIn | null, now = new Date()) =>
  run(req, user, (u, b, t) => settlePerson(db, u, b.key, localNow(b.localNow, t), t), now);

/** POST /api/edits/loans/<id>/settle { seen }: Settle that one loan (`seen`: its `updatedAt` as the page showed it). */
export const handleSettleLoan = (req: Request, db: Db, user: SignedIn | null, id: string, now = new Date()) =>
  run(req, user, (u, b, t) => withId(id, (n) => settleLoan(db, u, n, b.seen, localNow(b.localNow, t), t)), now);

/** POST /api/edits/categories { name, color, isIncome }. */
export const handleAddCategory = (req: Request, db: Db, user: SignedIn | null, now = new Date()) =>
  run(req, user, (u, b, t) => addCategory(db, u, b as never, localNow(b.localNow, t), t), now);

/** PATCH /api/edits/categories/<id> { name, color, isIncome }. */
export const handleEditCategory = (req: Request, db: Db, user: SignedIn | null, id: string, now = new Date()) =>
  run(req, user, (u, b, t) => withId(id, (n) => editCategory(db, u, n, b as never, localNow(b.localNow, t), t)), now);

/** POST /api/edits/conflicts/<id>: "Use this version". DELETE: "Dismiss". */
export const handleUseConflict = (req: Request, db: Db, user: SignedIn | null, id: string, now = new Date()) =>
  run(req, user, (u, b, t) => withId(id, (n) => useConflict(db, u, n, t, localNow(b.localNow, t))), now);

export const handleDismissConflict = (req: Request, db: Db, user: SignedIn | null, id: string, now = new Date()) =>
  run(req, user, (u) => withId(id, (n) => dismissConflict(db, u, n)), now);
