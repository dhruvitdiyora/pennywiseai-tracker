import { handleDeleteUser } from "@/server/account-api";
import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";

export async function DELETE(req: Request, ctx: RouteContext<"/api/admin/users/[id]">) {
  const { id } = await ctx.params;
  return handleDeleteUser(req, await getDb(), await userFrom(req.headers), id);
}
