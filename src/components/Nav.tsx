"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const items = [["/", "Home"], ["/import", "Import"]] as const;

/** A bar along the bottom on phones, a column on the left from `md` up. */
export function Nav() {
  const path = usePathname();
  return (
    <nav aria-label="Main" className="fixed inset-x-0 bottom-0 z-10 flex justify-around bg-card p-2 md:inset-y-0 md:right-auto md:w-52 md:flex-col md:justify-start md:gap-1 md:p-4">
      <span className="hidden px-4 py-3 text-lg font-bold md:block">PennyWise</span>
      {items.map(([href, label]) => (
        <Link key={href} href={href} aria-current={path === href ? "page" : undefined}
          className="flex min-h-11 items-center rounded-full px-5 text-muted aria-[current=page]:bg-high aria-[current=page]:font-medium aria-[current=page]:text-text">
          {label}
        </Link>
      ))}
      <SignOut />
    </nav>
  );
}

function SignOut() {
  return (
    <button className="min-h-11 cursor-pointer rounded-full px-5 text-left text-muted md:mt-auto"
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
