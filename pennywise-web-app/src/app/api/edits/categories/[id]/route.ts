import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleEditCategory } from "@/server/sync/web-api";

export async function PATCH(req: Request, ctx: RouteContext<"/api/edits/categories/[id]">) {
  const { id } = await ctx.params;
  return handleEditCategory(req, await getDb(), await userFrom(req.headers), id);
}
