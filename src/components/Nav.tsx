"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";

const items = [["/", "Home"], ["/transactions", "Transactions"], ["/accounts", "Accounts"], ["/analytics", "Analytics"], ["/import", "Import"]] as const;

const current = (path: string, href: string) => (href === "/" ? path === "/" : path === href || path.startsWith(`${href}/`));

/** A bar along the bottom on phones, a column on the left from `md` up. */
export function Nav({ hidden }: { hidden: boolean }) {
  const path = usePathname();
  return (
    <>
      <div className="flex justify-end gap-1 px-2 pt-2 md:hidden">
        <HideAmounts hidden={hidden} />
        <SignOut />
      </div>
      <nav aria-label="Main" className="fixed inset-x-0 bottom-0 z-10 flex justify-around gap-0.5 bg-card px-1 py-2 md:inset-y-0 md:right-auto md:w-52 md:flex-col md:justify-start md:gap-1 md:p-4">
        <span className="hidden px-4 py-3 text-lg font-bold md:block">PennyWise</span>
        {items.map(([href, label]) => (
          <Link key={href} href={href} aria-current={current(path, href) ? "page" : undefined}
            className="flex min-h-11 min-w-0 flex-1 items-center justify-center rounded-full px-1 text-xs text-muted aria-[current=page]:bg-high aria-[current=page]:font-medium aria-[current=page]:text-text sm:text-sm md:flex-none md:justify-start md:px-5 md:text-base">
            {label}
          </Link>
        ))}
        <div className="hidden md:mt-auto md:flex md:flex-col md:gap-1">
          <HideAmounts hidden={hidden} />
          <SignOut />
        </div>
      </nav>
    </>
  );
}

/** Masks every amount ("••••"), like the app's eye button. Kept in a cookie for a year. */
function HideAmounts({ hidden }: { hidden: boolean }) {
  const router = useRouter();
  return (
    <button type="button" aria-pressed={hidden} className="min-h-11 cursor-pointer rounded-full px-4 text-left text-sm text-muted aria-pressed:text-text md:px-5 md:text-base"
      onClick={() => {
        document.cookie = `pw_hide=${hidden ? "0" : "1"}; path=/; max-age=31536000; SameSite=Lax${location.protocol === "https:" ? "; Secure" : ""}`;
        router.refresh();
      }}>
      {hidden ? "Show amounts" : "Hide amounts"}
    </button>
  );
}

function SignOut() {
  return (
    <button type="button" className="min-h-11 cursor-pointer rounded-full px-4 text-left text-sm text-muted md:px-5 md:text-base"
      onClick={async () => {
        await fetch("/api/auth/sign-out", { method: "POST", headers: { "Content-Type": "application/json" }, body: "{}" }).catch(() => {});
        // A full load, so no data stays in the client cache.
        // eslint-disable-next-line @next/next/no-location-assign-relative-destination
        window.location.assign("/sign-in");
      }}>
      Sign out
    </button>
  );
}
