import "server-only";
import { cookies } from "next/headers";

/** The nav's "Hide amounts" switch: a cookie, so every server-rendered page can honour it. */
export const HIDE_COOKIE = "pw_hide";

export async function amountsHidden(): Promise<boolean> {
  return (await cookies()).get(HIDE_COOKIE)?.value === "1";
}
