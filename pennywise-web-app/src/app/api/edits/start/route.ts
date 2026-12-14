import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleStart } from "@/server/sync/web-api";

export async function POST(req: Request) {
  return handleStart(req, await getDb(), await userFrom(req.headers));
}
