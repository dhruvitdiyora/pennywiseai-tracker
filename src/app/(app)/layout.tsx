import { HideAmounts, Nav, SignOut } from "@/components/Nav";
import { amountsHidden } from "@/server/privacy";
import { requireOwner } from "@/server/session";

export default async function AppLayout({ children }: { children: React.ReactNode }) {
  await requireOwner();
  const hidden = await amountsHidden();
  return (
    <div className="relative isolate min-h-dvh">
      <div aria-hidden="true" className="backdrop pointer-events-none absolute inset-x-0 top-0 -z-10 h-[520px]" />
      <Nav hidden={hidden} />
      <div className="flex items-center justify-between px-4 pt-3 lg:hidden">
        <span className="flex items-center gap-2 font-bold tracking-tight">
          <span className="grid size-8 place-items-center rounded-lg bg-primary font-black text-on-primary" aria-hidden="true">₹</span>
          PennyWise
        </span>
        <span className="flex gap-2"><HideAmounts hidden={hidden} /><SignOut /></span>
      </div>
      <main className="mx-auto w-full max-w-[1240px] px-4 pt-4 pb-28 sm:px-6 lg:pt-8 lg:pr-8 lg:pb-12 lg:pl-72">{children}</main>
    </div>
  );
}
