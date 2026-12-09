import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleDismissConflict, handleUseConflict } from "@/server/sync/web-api";

export async function POST(req: Request, ctx: RouteContext<"/api/edits/conflicts/[id]">) {
  const { id } = await ctx.params;
  return handleUseConflict(req, await getDb(), await userFrom(req.headers), id);
}

export async function DELETE(req: Request, ctx: RouteContext<"/api/edits/conflicts/[id]">) {
  const { id } = await ctx.params;
  return handleDismissConflict(req, await getDb(), await userFrom(req.headers), id);
}
