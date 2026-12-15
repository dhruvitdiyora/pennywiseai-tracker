import { getDb } from "@/server/db";
import { handleActivityAct } from "@/server/sync/activity-api";

export async function POST(req: Request, ctx: RouteContext<"/api/sync/activity/[id]/undo">) {
  const { id } = await ctx.params;
  return handleActivityAct(req, await getDb(), id, "undo");
}
