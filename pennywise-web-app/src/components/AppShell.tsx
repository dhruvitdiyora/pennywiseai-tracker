import type { SignedIn } from "@/server/auth";
import { amountsHidden } from "@/server/privacy";
import { HideAmounts, Nav, SettingsButton, SignOut } from "./Nav";

/** The signed-in frame: the nav rail or dock, the phone's top bar, and the page. */
export async function AppShell({ user, children }: { user: SignedIn; children: React.ReactNode }) {
  const hidden = await amountsHidden();
  return (
    <div className="relative isolate min-h-dvh">
      <div aria-hidden="true" className="backdrop pointer-events-none absolute inset-x-0 top-0 -z-10 h-[520px]" />
      <Nav hidden={hidden} admin={user.role === "admin"} />
      <div className="flex items-center justify-between px-4 pt-3 lg:hidden">
        <span className="flex items-center gap-2 font-bold tracking-tight">
          <span className="grid size-8 place-items-center rounded-lg bg-primary font-black text-on-primary" aria-hidden="true">₹</span>
          PennyWise
        </span>
        <span className="flex gap-2"><HideAmounts hidden={hidden} /><SettingsButton /><SignOut /></span>
      </div>
      <main className="mx-auto w-full max-w-[1240px] px-4 pt-4 pb-28 sm:px-6 lg:pt-8 lg:pr-8 lg:pb-12 lg:pl-72">{children}</main>
    </div>
  );
}
