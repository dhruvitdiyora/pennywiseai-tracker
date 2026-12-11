import { getDb } from "@/server/db";
import { handleGoogleSignIn } from "@/server/sync/sign-in";

export async function POST(req: Request) {
  return handleGoogleSignIn(req, await getDb());
}
