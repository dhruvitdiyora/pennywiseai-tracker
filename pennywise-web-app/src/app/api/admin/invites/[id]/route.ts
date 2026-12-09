import { handleRevokeInvite } from "@/server/account-api";
import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";

export async function DELETE(req: Request, ctx: RouteContext<"/api/admin/invites/[id]">) {
  const { id } = await ctx.params;
  return handleRevokeInvite(req, await getDb(), await userFrom(req.headers), id);
}
