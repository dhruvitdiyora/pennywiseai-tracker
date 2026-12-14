import type { SignedIn } from "@/server/auth";
import { amountsHidden } from "@/server/privacy";
import { HideAmounts, Nav, RoundLink } from "./Nav";

/** The signed-in frame: the nav rail or dock, the phone's two buttons beside the page's title, and the page. */
export async function AppShell({ user, children }: { user: SignedIn; children: React.ReactNode }) {
  const hidden = await amountsHidden();
  return (
    <div className="relative isolate min-h-dvh">
      <div aria-hidden="true" className="backdrop pointer-events-none absolute inset-x-0 top-0 -z-10 h-[520px]" />
      <Nav hidden={hidden} admin={user.role === "admin"} />
      <div className="absolute top-[calc(var(--safe-top)+1rem)] right-[calc(var(--safe-right)+1rem)] flex gap-2 sm:right-[calc(var(--safe-right)+1.5rem)] lg:hidden"><HideAmounts hidden={hidden} /><RoundLink href="/people" label="People" icon="person" /><RoundLink href="/settings" label="Settings" icon="settings" /></div>
      <div className="pt-(--safe-top) pr-(--safe-right) pb-(--safe-bottom) pl-(--safe-left)">
        <main className="mx-auto w-full max-w-[1240px] px-4 pt-4 pb-28 sm:px-6 lg:pt-8 lg:pr-8 lg:pb-12 lg:pl-72">{children}</main>
      </div>
    </div>
  );
}
