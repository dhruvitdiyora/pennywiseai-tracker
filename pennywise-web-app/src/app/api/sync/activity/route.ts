import { getDb } from "@/server/db";
import { handleActivity } from "@/server/sync/activity-api";

export async function GET(req: Request) {
  return handleActivity(req, await getDb());
}
