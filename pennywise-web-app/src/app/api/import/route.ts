import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleImport } from "@/server/import/handler";

async function handle(req: Request) {
  const user = await userFrom(req.headers);
  return handleImport(req, await getDb(), user?.id ?? null);
}
export { handle as POST, handle as DELETE };
