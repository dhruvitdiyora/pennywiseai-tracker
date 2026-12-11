import "server-only";
import { type KeyObject, createPublicKey, verify } from "node:crypto";

/**
 * Checks a Google ID token (a JWT signed by Google) the way Google's docs ask: RS256 signature
 * against Google's published keys, `iss` Google, `aud` one of the site's client ids, not expired,
 * and a confirmed email. Nothing here talks to Google except fetching the public keys.
 */

export const GOOGLE_ISSUERS = ["accounts.google.com", "https://accounts.google.com"];
export const GOOGLE_CERTS_URL = "https://www.googleapis.com/oauth2/v3/certs";
/** Clock skew allowed on `exp` / `iat`, in seconds. */
export const CLOCK_SKEW = 60;

export interface GoogleClaims { sub: string; email: string; name: string }

export type IdTokenResult =
  | { ok: true; claims: GoogleClaims }
  | { ok: false; reason: "malformed" | "signature" | "issuer" | "audience" | "expired" | "email" };

/** Finds Google's public key for a key id; null when there is none. */
export type KeySource = (kid: string) => Promise<KeyObject | null>;

const b64 = (part: string) => Buffer.from(part, "base64url");

function parseJson(part: string): Record<string, unknown> | null {
  try {
    const v = JSON.parse(b64(part).toString("utf8")) as unknown;
    return typeof v === "object" && v !== null && !Array.isArray(v) ? (v as Record<string, unknown>) : null;
  } catch {
    return null;
  }
}

export async function verifyGoogleIdToken(token: unknown, audiences: string[], keys: KeySource, now = new Date()): Promise<IdTokenResult> {
  if (typeof token !== "string" || token.length > 8192) return { ok: false, reason: "malformed" };
  const parts = token.split(".");
  if (parts.length !== 3 || parts.some((p) => !/^[A-Za-z0-9_-]+$/.test(p))) return { ok: false, reason: "malformed" };
  const [h, p, sig] = parts as [string, string, string];
  const header = parseJson(h);
  const claims = parseJson(p);
  if (!header || !claims) return { ok: false, reason: "malformed" };
  // Only RS256: never "none", never an HMAC with a public key as the secret.
  if (header.alg !== "RS256" || typeof header.kid !== "string") return { ok: false, reason: "signature" };
  const key = await keys(header.kid);
  if (!key || !verify("sha256", Buffer.from(`${h}.${p}`), key, b64(sig))) return { ok: false, reason: "signature" };

  if (typeof claims.iss !== "string" || !GOOGLE_ISSUERS.includes(claims.iss)) return { ok: false, reason: "issuer" };
  const aud = claims.aud;
  const auds = Array.isArray(aud) ? aud : [aud];
  if (!auds.some((a) => typeof a === "string" && audiences.includes(a))) return { ok: false, reason: "audience" };
  const t = Math.floor(now.getTime() / 1000);
  if (typeof claims.exp !== "number" || claims.exp + CLOCK_SKEW < t) return { ok: false, reason: "expired" };
  if (typeof claims.iat === "number" && claims.iat - CLOCK_SKEW > t) return { ok: false, reason: "expired" };
  if (typeof claims.sub !== "string" || !claims.sub) return { ok: false, reason: "malformed" };
  const verified = claims.email_verified === true || claims.email_verified === "true";
  if (typeof claims.email !== "string" || !claims.email.includes("@") || !verified) return { ok: false, reason: "email" };
  return { ok: true, claims: { sub: claims.sub, email: claims.email.toLowerCase(), name: typeof claims.name === "string" ? claims.name : "" } };
}

/**
 * Google's keys, fetched when needed and kept as long as Google's Cache-Control says (an hour
 * when it says nothing). An unknown key id fetches again, at most once a minute, since Google
 * rotates its keys.
 */
export function googleKeys(fetcher: typeof fetch = fetch, url = GOOGLE_CERTS_URL, clock = Date.now): KeySource {
  let cache = new Map<string, KeyObject>();
  let fresh = 0;
  let fetched = 0;
  async function load(now: number) {
    fetched = now;
    const res = await fetcher(url, { cache: "no-store" });
    if (!res.ok) throw new Error(`Google's keys answered ${res.status}`);
    const body = (await res.json()) as { keys?: Array<Record<string, unknown>> };
    const next = new Map<string, KeyObject>();
    for (const jwk of body.keys ?? []) {
      if (typeof jwk.kid !== "string" || jwk.kty !== "RSA") continue;
      try { next.set(jwk.kid, createPublicKey({ key: jwk as never, format: "jwk" })); } catch { /* skip a bad key */ }
    }
    const maxAge = /max-age=(\d+)/.exec(res.headers.get("cache-control") ?? "")?.[1];
    fresh = now + (maxAge ? Number(maxAge) : 3600) * 1000;
    cache = next;
  }
  return async (kid) => {
    const now = clock();
    if (now >= fresh || (!cache.has(kid) && now - fetched > 60_000)) await load(now);
    return cache.get(kid) ?? null;
  };
}
