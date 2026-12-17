import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { handleSettleLoan } from "@/server/sync/web-api";

export async function POST(req: Request, ctx: RouteContext<"/api/edits/loans/[id]/settle">) {
  const { id } = await ctx.params;
  return handleSettleLoan(req, await getDb(), await userFrom(req.headers), id);
}
