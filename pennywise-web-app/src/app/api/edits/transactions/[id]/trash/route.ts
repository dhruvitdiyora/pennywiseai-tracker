import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleTrashTransaction } from "@/server/sync/web-api";

export async function POST(req: Request, ctx: RouteContext<"/api/edits/transactions/[id]/trash">) {
  const { id } = await ctx.params;
  return handleTrashTransaction(req, await getDb(), await userFrom(req.headers), id);
}
