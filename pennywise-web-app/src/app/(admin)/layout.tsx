import { AppShell } from "@/components/AppShell";
import { requireAdmin } from "@/server/session";

/**
 * Admin pages sit outside (app) so the role check runs before anything streams: a member
 * gets a real 404 status, not a not-found page sent with 200 after a loading screen.
 */
export default async function AdminLayout({ children }: { children: React.ReactNode }) {
  return <AppShell user={await requireAdmin()}>{children}</AppShell>;
}
