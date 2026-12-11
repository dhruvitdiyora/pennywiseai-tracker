import { handleConfig } from "@/server/sync/sign-in";

export const dynamic = "force-dynamic";

export function GET() {
  return handleConfig();
}
