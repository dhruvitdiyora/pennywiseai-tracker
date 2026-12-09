import { getDb } from "@/server/db";
import { handlePair } from "@/server/sync/api";

export async function POST(req: Request) {
  return handlePair(req, await getDb());
}
