import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleAddCategory } from "@/server/sync/web-api";

export async function POST(req: Request) {
  return handleAddCategory(req, await getDb(), await userFrom(req.headers));
}
