import { getDb } from "@/server/db";
import { handlePull } from "@/server/sync/api";

export async function GET(req: Request) {
  return handlePull(req, await getDb());
}
