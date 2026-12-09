import { getDb } from "@/server/db";
import { handlePush } from "@/server/sync/api";

export async function POST(req: Request) {
  return handlePush(req, await getDb());
}
