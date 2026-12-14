"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useRef } from "react";
import { AppMark } from "./AppMark";
import { Icon, type IconName } from "./icons";
import { DOCK, RAIL, isCurrent } from "./nav-items";

/**
 * The phone's "+" above the dock. As in the app (FabStackVisibility.kt) it shows only where nothing
 * lies under it, at the end of the page or on a page too short to scroll, so it never covers a
 * row's amount; the tops of Home and Transactions have their own. It is always there for a keyboard
 * or a screen reader, and shows when focused.
 */
function AddButton() {
  const ref = useRef<HTMLAnchorElement>(null);
  useEffect(() => {
    let frame = 0;
    const set = () => {
      frame = 0;
      if (ref.current) ref.current.dataset.show = String(scrollY + innerHeight >= document.documentElement.scrollHeight - 12);
    };
    const later = () => { frame ||= requestAnimationFrame(set); };
    set();
    addEventListener("scroll", later, { passive: true });
    const size = new ResizeObserver(later);
    size.observe(document.body);
    return () => { removeEventListener("scroll", later); size.disconnect(); cancelAnimationFrame(frame); };
  }, []);
  return (
    <Link ref={ref} href="/transactions/new" aria-label="Add transaction" title="Add transaction"
      className="pointer-events-none absolute right-[calc(var(--safe-right)+1rem)] bottom-[calc(max(0.75rem,var(--safe-bottom))+5rem)] grid size-14 scale-75 place-items-center rounded-[20px] bg-fill opacity-0 shadow-lg shadow-black/25 transition-[scale,opacity,border-radius] duration-200 focus-visible:pointer-events-auto focus-visible:scale-100 focus-visible:opacity-100 active:rounded-xl data-[show=true]:pointer-events-auto data-[show=true]:scale-100 data-[show=true]:opacity-100">
      <Icon name="plus" className="size-6" />
    </Link>
  );
}

/**
 * The phone's floating dock (PennyWiseBottomNavigation.kt): a round tab each, the current one open
 * with its name, and "+" above it at the right. As in the app it belongs to the four tabs; a page
 * opened from one has its own way back instead.
 */
export function Dock() {
  const path = usePathname();
  if (!DOCK.some((i) => i.href === path)) return null;
  return (
    <>
      {/* Keeps the end of the page clear of what floats over it. */}
      <div aria-hidden="true" className="h-40 lg:hidden" />
      <div className="pointer-events-none fixed inset-x-0 bottom-0 z-40 bg-linear-to-t from-page to-transparent pt-10 pr-(--safe-right) pb-[max(0.75rem,var(--safe-bottom))] pl-(--safe-left) lg:hidden">
        <AddButton key={path} />
        <nav aria-label="Main" className="glass pointer-events-auto mx-auto flex w-fit items-center gap-1.5 rounded-full p-2.5 shadow-lg shadow-black/15 min-[360px]:gap-2 min-[360px]:px-3">
          {DOCK.map(({ href, label, icon }) => (
            <Link key={href} href={href} aria-label={label} aria-current={isCurrent(path, href) ? "page" : undefined}
              className="group press flex h-11 min-w-13 items-center justify-center rounded-full bg-(--tab) px-3.5 text-text aria-[current=page]:bg-(--tab-on) min-[360px]:min-w-14 min-[360px]:px-4">
              <Icon name={icon} className="size-6" />
              <span className="grid grid-cols-[0fr] transition-[grid-template-columns] duration-300 ease-[cubic-bezier(.2,1.2,.4,1)] min-[360px]:group-aria-[current=page]:grid-cols-[1fr]">
                <span className="overflow-hidden text-sm font-semibold whitespace-nowrap opacity-0 transition-opacity duration-200 group-aria-[current=page]:opacity-100"><span className="pl-2">{label}</span></span>
              </span>
            </Link>
          ))}
        </nav>
      </div>
    </>
  );
}

const railRow = "tap flex min-h-12 w-full items-center gap-3 rounded-full px-4 text-left text-[15px] text-muted aria-[current=page]:bg-fill aria-[current=page]:font-semibold aria-[current=page]:text-text";

/** The same places on a wide screen, as a card down the left side, with what a phone keeps in Settings. */
export function Rail({ hidden, admin }: { hidden: boolean; admin: boolean }) {
  const path = usePathname();
  const to = (href: string, label: string, icon: IconName) => (
    <Link key={href} href={href} aria-current={isCurrent(path, href) ? "page" : undefined} className={railRow}><Icon name={icon} className="size-6" />{label}</Link>
  );
  return (
    <nav aria-label="Main" className="fixed inset-y-4 left-[calc(var(--safe-left)+1rem)] z-40 hidden w-60 flex-col gap-1 overflow-y-auto rounded-[28px] bg-card p-3 lg:flex">
      <Link href="/" className="mb-3 flex min-h-12 items-center gap-3 px-3 pt-1">
        <AppMark className="size-9" />
        <span className="rounded-type text-lg font-bold">Kharcha Paani</span>
      </Link>
      <Link href="/transactions/new" className="press mb-3 flex min-h-13 items-center gap-3 rounded-[20px] bg-primary px-4 text-[15px] font-semibold text-on-primary active:rounded-xl"><Icon name="plus" className="size-6" />Add transaction</Link>
      {RAIL.map(({ href, label, icon }) => to(href, label, icon))}
      <div className="mt-auto flex flex-col gap-1 pt-4">
        {admin && to("/admin", "Admin", "shield")}
        {to("/settings", "Settings", "settings")}
        <HideAmounts hidden={hidden} className={railRow} text />
        <SignOut className={railRow} />
      </div>
    </nav>
  );
}

/** Masks every amount ("••••"), like the app's eye button. Kept in a cookie for a year. */
export function HideAmounts({ hidden, className, text = false, children }: { hidden: boolean; className: string; text?: boolean; children?: React.ReactNode }) {
  const router = useRouter();
  const says = hidden ? "Show amounts" : "Hide amounts";
  return (
    <button type="button" aria-pressed={hidden} aria-label={text || children ? undefined : "Hide amounts"} title={text || children ? undefined : says} className={className}
      onClick={() => {
        document.cookie = `pw_hide=${hidden ? "0" : "1"}; path=/; max-age=31536000; SameSite=Lax${location.protocol === "https:" ? "; Secure" : ""}`;
        router.refresh();
      }}>
      {children ?? <><Icon name={hidden ? "eyeOff" : "eye"} className="size-6" />{text && says}</>}
    </button>
  );
}

export function SignOut({ className, children }: { className: string; children?: React.ReactNode }) {
  return (
    <button type="button" className={className}
      onClick={async () => {
        await fetch("/api/auth/sign-out", { method: "POST", headers: { "Content-Type": "application/json" }, body: "{}" }).catch(() => {});
        // A full load, so no data stays in the client cache.
        // eslint-disable-next-line @next/next/no-location-assign-relative-destination
        window.location.assign("/sign-in");
      }}>
      {children ?? <><Icon name="logout" className="size-6" />Sign out</>}
    </button>
  );
}
