import "server-only";
import { headers } from "next/headers";
import { notFound, redirect } from "next/navigation";
import { type SignedIn, hasUsers, userFrom } from "./auth";
import { getDb } from "./db";

/** For pages and layouts: the signed-in user, or off to sign in (or first-run setup). */
export async function requireUser(): Promise<SignedIn> {
  const user = await userFrom(await headers());
  if (user) return user;
  redirect((await hasUsers(await getDb())) ? "/sign-in" : "/setup");
}

/** For admin pages: an admin, or a plain 404 for everyone else (signed out: off to sign in). */
export async function requireAdmin(): Promise<SignedIn> {
  const user = await requireUser();
  if (user.role !== "admin") notFound();
  return user;
}
