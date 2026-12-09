import { handleInviteForGoogle } from "@/server/account-api";
import { getDb } from "@/server/db";

export async function POST(req: Request) {
  return handleInviteForGoogle(req, await getDb());
}
