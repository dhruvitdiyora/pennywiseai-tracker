import { getDb } from "@/server/db";
import { handleStatus } from "@/server/sync/api";

export async function GET(req: Request) {
  return handleStatus(req, await getDb());
}
