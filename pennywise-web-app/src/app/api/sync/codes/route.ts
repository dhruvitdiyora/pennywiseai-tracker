import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleCreateCode } from "@/server/sync/api";

export async function POST(req: Request) {
  return handleCreateCode(req, await getDb(), await userFrom(req.headers));
}
