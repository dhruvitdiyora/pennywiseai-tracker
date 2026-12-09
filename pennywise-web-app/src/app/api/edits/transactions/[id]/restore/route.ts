import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleRestoreTransaction } from "@/server/sync/web-api";

export async function POST(req: Request, ctx: RouteContext<"/api/edits/transactions/[id]/restore">) {
  const { id } = await ctx.params;
  return handleRestoreTransaction(req, await getDb(), await userFrom(req.headers), id);
}
