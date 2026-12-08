import "server-only";
import { headers } from "next/headers";
import { redirect } from "next/navigation";
import { hasOwner, ownerFrom } from "./auth";
import { getDb } from "./db";

/** For pages and layouts: the owner, or off to sign in (or first-run setup). */
export async function requireOwner() {
  const owner = await ownerFrom(await headers());
  if (owner) return owner;
  redirect((await hasOwner(await getDb())) ? "/sign-in" : "/setup");
}
