import { ownerFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleImport } from "@/server/import/handler";

async function handle(req: Request) {
  const owner = await ownerFrom(req.headers);
  return handleImport(req, await getDb(), owner !== null);
}
export { handle as POST, handle as DELETE };
