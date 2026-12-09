import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleAddTransaction } from "@/server/sync/web-api";

export async function POST(req: Request) {
  return handleAddTransaction(req, await getDb(), await userFrom(req.headers));
}
