import "server-only";
import { cookies } from "next/headers";
import { cache } from "react";

/** The nav's "Hide amounts" switch: a cookie, so every server-rendered page can honour it. */
export const HIDE_COOKIE = "pw_hide";

// One per request (React's cache), so <Money> can read it without waiting on anything.
const request = cache((): { hidden: boolean | null } => ({ hidden: null }));

/** Reads the switch for this request. A page calls it before rendering any amount. */
export async function amountsHidden(): Promise<boolean> {
  const hidden = (await cookies()).get(HIDE_COOKIE)?.value === "1";
  request().hidden = hidden;
  return hidden;
}

/** The switch as [amountsHidden] read it; masked if a page forgot to read it. */
export function hiddenForRequest(): boolean {
  return request().hidden ?? true;
}
