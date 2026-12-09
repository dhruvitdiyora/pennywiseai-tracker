import { handleCreateInvite } from "@/server/account-api";
import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";

export async function POST(req: Request) {
  return handleCreateInvite(req, await getDb(), await userFrom(req.headers));
}
