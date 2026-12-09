import "server-only";
import type { SignedIn } from "./auth";
import type { Db } from "./db";
import { INVITE_COOKIE, createInvite, revokeInvite, usableInvite } from "./invites";
import { type DeleteResult, deleteOwnAccount, deleteUser } from "./users";

/**
 * The account and admin routes, as plain functions of the request, the database and who is
 * signed in, so tests can call them. Like the import, each needs the site's own header (the
 * CSRF check); admin ones answer 404 to anyone who isn't an admin.
 */

const fail = (status: number, error: string) => Response.json({ error }, { status });
const NOT_FOUND = () => fail(404, "Not found.");

function guard(req: Request, user: SignedIn | null, admin: boolean): Response | null {
  if (!user) return fail(401, "Sign in first.");
  if (admin && user.role !== "admin") return NOT_FOUND();
  if (req.headers.get("x-pennywise") !== "1") return fail(403, "Not allowed.");
  return null;
}

const baseURL = () => (process.env.BETTER_AUTH_URL ?? "http://localhost:3400").replace(/\/+$/, "");
export const inviteLink = (token: string) => `${baseURL()}/invite/${token}`;

/** POST { note?, days? }: a new invite link. The token is shown once and never stored. */
export async function handleCreateInvite(req: Request, db: Db, user: SignedIn | null): Promise<Response> {
  const refused = guard(req, user, true);
  if (refused) return refused;
  const body = (await req.json().catch(() => ({}))) as { note?: unknown; days?: unknown };
  const note = typeof body.note === "string" ? body.note : null;
  const days = typeof body.days === "number" && Number.isFinite(body.days) ? body.days : undefined;
  const { token, invite } = await createInvite(db, user!.id, { note, days });
  return Response.json({ id: invite.id, link: inviteLink(token), expiresAt: invite.expiresAt });
}

export async function handleRevokeInvite(req: Request, db: Db, user: SignedIn | null, id: string): Promise<Response> {
  const refused = guard(req, user, true);
  if (refused) return refused;
  return (await revokeInvite(db, id)) ? Response.json({ ok: true }) : fail(409, "That invite is already used, revoked or gone.");
}

const DELETE_ERRORS: Record<Exclude<DeleteResult, "deleted">, [number, string]> = {
  "not-found": [404, "Not found."],
  self: [409, "You can't delete your own account here."],
  "last-admin": [409, "That's the last admin. The site needs one."],
  admin: [409, "An admin can't delete their own account."],
};
const deleted = (r: DeleteResult) => (r === "deleted" ? Response.json({ ok: true }) : fail(...DELETE_ERRORS[r]));

/** An admin deletes another user and all their data. */
export async function handleDeleteUser(req: Request, db: Db, user: SignedIn | null, id: string): Promise<Response> {
  const refused = guard(req, user, true);
  if (refused) return refused;
  return deleted(await deleteUser(db, user!.id, id));
}

/** The signed-in member deletes their own account and data. */
export async function handleDeleteSelf(req: Request, db: Db, user: SignedIn | null): Promise<Response> {
  const refused = guard(req, user, false);
  if (refused) return refused;
  return deleted(await deleteOwnAccount(db, user!.id));
}

/**
 * POST { token }, from the invite page before it sends someone to Google: keeps the invite in
 * a short-lived HttpOnly cookie that Google's redirect back brings along, where the sign-up
 * uses it. A bad or used token sets nothing.
 */
export async function handleInviteForGoogle(req: Request, db: Db): Promise<Response> {
  if (req.headers.get("x-pennywise") !== "1") return fail(403, "Not allowed.");
  const body = (await req.json().catch(() => ({}))) as { token?: unknown };
  const token = typeof body.token === "string" ? body.token : null;
  if (!(await usableInvite(db, token))) return fail(403, "This invite link doesn't work any more. Ask for a new one.");
  const secure = baseURL().startsWith("https://") ? "; Secure" : "";
  return Response.json({ ok: true }, {
    headers: { "Set-Cookie": `${INVITE_COOKIE}=${token}; Path=/api/auth; Max-Age=900; HttpOnly; SameSite=Lax${secure}`, "Cache-Control": "no-store" },
  });
}
