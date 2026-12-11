import { getDb } from "@/server/db";
import { handlePasswordSignIn } from "@/server/sync/sign-in";

export async function POST(req: Request) {
  return handlePasswordSignIn(req, await getDb());
}
