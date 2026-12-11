import { Avatar } from "@/components/Avatar";
import { Chips } from "@/components/Chips";
import { Money } from "@/components/money";
import type { Dec } from "@/core/decimal";
import { initials } from "@/core/icons";

type ByCurrency = Map<string, Dec>;

/**
 * What is open with someone, one line per currency (never added together): "Owes you …" in the
 * income colour, "You owe …" in the debt colour, or "Settled up" — the phone's group rows.
 */
export function Balances({ owesYou, youOwe, className = "" }: { owesYou: ByCurrency; youOwe: ByCurrency; className?: string }) {
  if (owesYou.size === 0 && youOwe.size === 0) return <span className={`text-sm text-muted ${className}`}>Settled up</span>;
  return (
    <span className={`flex flex-col items-end gap-0.5 text-sm ${className}`}>
      {[...owesYou].map(([c, a]) => <span key={`o${c}`} className="whitespace-nowrap">Owes you <Money amount={a} currency={c} tone="INCOME" className="font-semibold" /></span>)}
      {[...youOwe].map(([c, a]) => <span key={`y${c}`} className="whitespace-nowrap">You owe <Money amount={a} currency={c} className="font-semibold text-credit" /></span>)}
    </span>
  );
}

/** People | Groups, the two halves of the People section. */
export function PeopleTabs({ current }: { current: "people" | "groups" }) {
  return (
    <div className="mb-4">
      <Chips label="Show" items={[
        { href: "/people", text: "People", current: current === "people" },
        { href: "/people/groups", text: "Split groups", current: current === "groups" },
      ]} />
    </div>
  );
}

/** A person's identity avatar (initials on their name's hue), as the phone's IdentityAvatar. */
export const PersonAvatar = ({ name, size = 40 }: { name: string; size?: number }) => <Avatar avatar={initials(name)} size={size} />;

/** Up to four overlapping avatars, then "+N", as the phone's Split groups card. */
export function Faces({ names }: { names: string[] }) {
  const shown = names.slice(0, 4);
  return (
    <span className="flex items-center" aria-hidden="true">
      {shown.map((n, i) => (
        <span key={`${n}${i}`} className={`rounded-[38%] ring-2 ring-card ${i > 0 ? "-ml-1" : ""}`}><PersonAvatar name={n} size={28} /></span>
      ))}
      {names.length > shown.length && (
        <span className="-ml-1 grid size-7 place-items-center rounded-[38%] bg-high text-xs font-semibold text-muted ring-2 ring-card">+{names.length - shown.length}</span>
      )}
    </span>
  );
}

/** A tappable row in a card's list. */
export const rowLink = "-mx-2 flex min-h-16 items-center gap-3 rounded-2xl px-2 py-2 transition-colors hover:bg-[color-mix(in_srgb,var(--text)_6%,transparent)]";
