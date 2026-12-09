import "server-only";
import type { Db } from "../db";
import { BackupError, parseBackup } from "./parse";
import { deleteSnapshot, replaceSnapshot } from "./store";

// Receipts are embedded in a backup (up to 50 MB of PDFs, plus photos) even though we drop them.
export const MAX_UPLOAD = 128 * 1024 * 1024;

const fail = (status: number, error: string) => Response.json({ error }, { status });

/** The body as text, or null once it passes `max`. Held in memory only. */
async function readCapped(req: Request, max: number): Promise<string | null> {
  if (Number(req.headers.get("content-length")) > max) return null;
  const decoder = new TextDecoder("utf-8", { fatal: true });
  let size = 0;
  let text = "";
  for await (const chunk of (req.body ?? []) as AsyncIterable<Uint8Array>) {
    size += chunk.byteLength;
    if (size > max) return null;
    text += decoder.decode(chunk, { stream: true });
  }
  return text + decoder.decode();
}

/**
 * The custom header is the CSRF check: another site can't set it without a preflight we
 * never answer, and the session cookie is SameSite=Lax besides.
 */
/** Loads or deletes the signed-in user's data: [userId] is theirs, null when signed out. */
export async function handleImport(req: Request, db: Db, userId: string | null, max = MAX_UPLOAD): Promise<Response> {
  if (!userId) return fail(401, "Sign in first.");
  if (req.headers.get("x-pennywise") !== "1") return fail(403, "Not allowed.");
  try {
    if (req.method === "DELETE") {
      await deleteSnapshot(db, userId);
      return Response.json({ ok: true });
    }
    const text = await readCapped(req, max);
    if (text === null) return fail(413, `That file is over ${Math.round(max / 1024 / 1024)} MB. Export again without receipts.`);
    const backup = parseBackup(text);
    await replaceSnapshot(db, userId, backup);
    return Response.json({ counts: backup.counts });
  } catch (e) {
    if (e instanceof BackupError) return fail(422, e.message);
    if (e instanceof TypeError && (e as { code?: string }).code === "ERR_ENCODING_INVALID_ENCODED_DATA") return fail(422, "That isn't a PennyWise backup file.");
    // A database error's message and parameters quote rows, so only its code is logged.
    const cause = (e as { cause?: { code?: unknown } })?.cause;
    console.error("import failed", String(cause?.code ?? "unknown").slice(0, 20));
    return fail(500, "The import failed. Your previous data is unchanged.");
  }
}
