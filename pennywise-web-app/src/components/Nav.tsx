"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { Icon, type IconName } from "./icons";

const items: [string, string, IconName][] = [
  ["/", "Home", "home"], ["/transactions", "Transactions", "list"], ["/accounts", "Accounts", "bank"],
  ["/people", "People", "person"], ["/analytics", "Analytics", "chart"], ["/import", "Import", "upload"],
];

const current = (path: string, href: string) => (href === "/" ? path === "/" : path === href || path.startsWith(`${href}/`));

/** A floating dock along the bottom on phones (the app's NavDock), a glass rail on the left from `lg` up. */
export function Nav({ hidden, admin }: { hidden: boolean; admin: boolean }) {
  const path = usePathname();
  return (
    <nav aria-label="Main" className="glass fixed inset-x-3 bottom-3 z-20 flex justify-around gap-1 rounded-[28px] p-1.5 shadow-lg shadow-black/10 lg:inset-y-4 lg:right-auto lg:left-4 lg:w-60 lg:flex-col lg:justify-start lg:p-3 lg:shadow-none">
      <Link href="/" className="mb-4 hidden items-center gap-3 px-3 pt-2 lg:flex">
        <span className="grid size-9 place-items-center rounded-xl bg-primary text-lg font-black text-on-primary" aria-hidden="true">₹</span>
        <span className="text-lg font-bold tracking-tight">PennyWise</span>
      </Link>
      {items.map(([href, label, icon]) => (
        <Link key={href} href={href} aria-current={current(path, href) ? "page" : undefined}
          className="group flex min-h-12 min-w-0 flex-1 flex-col items-center justify-center gap-0.5 rounded-[22px] px-1 text-[11px] text-muted transition-colors hover:text-text aria-[current=page]:bg-[color-mix(in_srgb,var(--primary)_18%,transparent)] aria-[current=page]:font-semibold aria-[current=page]:text-text lg:flex-none lg:flex-row lg:justify-start lg:gap-3 lg:px-4 lg:text-[15px]">
          <Icon name={icon} className="size-6 group-aria-[current=page]:text-primary lg:size-5" />
          <span className="truncate">{label}</span>
        </Link>
      ))}
      <div className="hidden lg:mt-auto lg:flex lg:flex-col lg:gap-1">
        {admin && <SideLink href="/admin" icon="shield" current={current(path, "/admin")}>Admin</SideLink>}
        <SideLink href="/settings" icon="settings" current={current(path, "/settings")}>Settings</SideLink>
        <HideAmounts hidden={hidden} wide />
        <SignOut wide />
      </div>
    </nav>
  );
}

const sideButton = "flex min-h-11 cursor-pointer items-center gap-3 rounded-[22px] px-4 text-left text-[15px] text-muted hover:text-text";
const roundButton = "glass grid size-11 cursor-pointer place-items-center rounded-full text-muted hover:text-text";

function SideLink({ href, icon, current, children }: { href: string; icon: IconName; current: boolean; children: string }) {
  return (
    <Link href={href} aria-current={current ? "page" : undefined}
      className={`${sideButton} aria-[current=page]:bg-[color-mix(in_srgb,var(--primary)_18%,transparent)] aria-[current=page]:font-semibold aria-[current=page]:text-text`}>
      <Icon name={icon} />{children}
    </Link>
  );
}

/** Settings, as a round button in the phone's top bar. */
export function SettingsButton() {
  return (
    <Link href="/settings" aria-label="Settings" title="Settings" className={roundButton}>
      <Icon name="settings" />
    </Link>
  );
}

/** Masks every amount ("••••"), like the app's eye button. Kept in a cookie for a year. */
export function HideAmounts({ hidden, wide = false }: { hidden: boolean; wide?: boolean }) {
  const router = useRouter();
  return (
    <button type="button" aria-pressed={hidden} aria-label={wide ? undefined : "Hide amounts"} title={wide ? undefined : hidden ? "Show amounts" : "Hide amounts"}
      className={wide ? sideButton : roundButton}
      onClick={() => {
        document.cookie = `pw_hide=${hidden ? "0" : "1"}; path=/; max-age=31536000; SameSite=Lax${location.protocol === "https:" ? "; Secure" : ""}`;
        router.refresh();
      }}>
      <Icon name={hidden ? "eyeOff" : "eye"} />
      {wide && (hidden ? "Show amounts" : "Hide amounts")}
    </button>
  );
}

export function SignOut({ wide = false }: { wide?: boolean }) {
  return (
    <button type="button" aria-label={wide ? undefined : "Sign out"} title={wide ? undefined : "Sign out"} className={wide ? sideButton : roundButton}
      onClick={async () => {
        await fetch("/api/auth/sign-out", { method: "POST", headers: { "Content-Type": "application/json" }, body: "{}" }).catch(() => {});
        // A full load, so no data stays in the client cache.
        // eslint-disable-next-line @next/next/no-location-assign-relative-destination
        window.location.assign("/sign-in");
      }}>
      <Icon name="logout" />
      {wide && "Sign out"}
    </button>
  );
}
