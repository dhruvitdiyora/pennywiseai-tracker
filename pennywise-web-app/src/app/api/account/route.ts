import { handleDeleteSelf } from "@/server/account-api";
import { userFrom } from "@/server/auth";
import { getDb } from "@/server/db";

/** The signed-in member's own account: DELETE removes it and all their data. */
export async function DELETE(req: Request) {
  return handleDeleteSelf(req, await getDb(), await userFrom(req.headers));
}
