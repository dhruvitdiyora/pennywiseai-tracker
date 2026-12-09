import { getDb } from "@/server/db";
import { handleUnpair } from "@/server/sync/api";

export async function POST(req: Request) {
  return handleUnpair(req, await getDb());
}
