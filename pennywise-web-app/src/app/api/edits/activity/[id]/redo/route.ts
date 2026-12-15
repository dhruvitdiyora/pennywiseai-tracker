import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleSiteActivityAct } from "@/server/sync/activity-api";

export async function POST(req: Request, ctx: RouteContext<"/api/edits/activity/[id]/redo">) {
  const { id } = await ctx.params;
  return handleSiteActivityAct(req, await getDb(), await userFrom(req.headers), id, "redo");
}
