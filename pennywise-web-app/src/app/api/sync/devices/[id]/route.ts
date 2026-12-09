import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleRevokeDevice } from "@/server/sync/api";

export async function DELETE(req: Request, ctx: RouteContext<"/api/sync/devices/[id]">) {
  const { id } = await ctx.params;
  return handleRevokeDevice(req, await getDb(), await userFrom(req.headers), id);
}
