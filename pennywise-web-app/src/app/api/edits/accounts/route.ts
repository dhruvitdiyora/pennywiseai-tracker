import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleAddAccount } from "@/server/sync/web-api";

export async function POST(req: Request) {
  return handleAddAccount(req, await getDb(), await userFrom(req.headers));
}
