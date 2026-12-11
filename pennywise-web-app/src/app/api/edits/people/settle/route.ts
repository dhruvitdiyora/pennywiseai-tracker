import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleSettlePerson } from "@/server/sync/web-api";

export async function POST(req: Request) {
  return handleSettlePerson(req, await getDb(), await userFrom(req.headers));
}
