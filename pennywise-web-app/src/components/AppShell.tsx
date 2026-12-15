import type { SignedIn } from "@/server/auth";
import { amountsHidden } from "@/server/privacy";
import { Dock, Rail } from "./Nav";

/** The signed-in frame: the rail on a wide screen, the dock and its "+" on a phone, and the page between. */
export async function AppShell({ user, children }: { user: SignedIn; children: React.ReactNode }) {
  const hidden = await amountsHidden();
  return (
    <div className="relative isolate min-h-dvh">
      <Rail hidden={hidden} admin={user.role === "admin"} />
      <div className="pr-(--safe-right) pb-(--safe-bottom) pl-(--safe-left) lg:pl-68">
        <main className="mx-auto w-full max-w-[1200px] px-4 pb-10 lg:px-6">{children}</main>
      </div>
      <Dock />
    </div>
  );
}
