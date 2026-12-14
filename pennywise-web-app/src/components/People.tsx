import { Avatar } from "@/components/Avatar";
import { Icon } from "@/components/icons";
import { Money } from "@/components/money";
import type { Dec } from "@/core/decimal";
import { initials } from "@/core/icons";
import { Segments } from "./Chips";

type ByCurrency = Map<string, Dec>;

/**
 * What is open with someone, one line per currency (never added together): the amount in green
 * with "Owed to you" under it, or in the debt colour with "You owe", or "Settled up" — the phone's
 * Loans rows.
 */
export function Balances({ owesYou, youOwe, className = "" }: { owesYou: ByCurrency; youOwe: ByCurrency; className?: string }) {
  if (owesYou.size === 0 && youOwe.size === 0) return <span className={`text-sm text-muted ${className}`}>Settled up</span>;
  const side = (says: string, amounts: ByCurrency, tone: string) => amounts.size > 0 && (
    <span className="block">
      {[...amounts].map(([c, a]) => <span key={c} className="block"><Money amount={a} currency={c} fit={13} className={`font-semibold tracking-[.02em] ${tone}`} /></span>)}
      <span className="block text-xs text-muted">{says}</span>
    </span>
  );
  return (
    <span className={`flex flex-col gap-1 ${className}`}>
      {side("Owed to you", owesYou, "text-income")}
      {side("You owe", youOwe, "text-credit")}
    </span>
  );
}

/** People | Split groups, the two halves of the People section. */
export function PeopleTabs({ current }: { current: "people" | "groups" }) {
  return (
    <div className="mb-4">
      <Segments label="Show" items={[
        { href: "/people", text: "People", current: current === "people" },
        { href: "/people/groups", text: "Split groups", current: current === "groups" },
      ]} />
    </div>
  );
}

/** A person's identity avatar (initials on their name's hue), as the phone's IdentityAvatar. */
export const PersonAvatar = ({ name, size = 48, round }: { name: string; size?: number; round?: boolean }) => <Avatar avatar={initials(name)} size={size} round={round} />;

/** Up to four overlapping avatars, then "+N", as the phone's Split groups card. [ring] is the colour behind them. */
export function Faces({ names, size = 30, ring = "ring-card" }: { names: string[]; size?: number; ring?: string }) {
  const shown = names.slice(0, 4);
  return (
    <span className="flex items-center" aria-hidden="true">
      {shown.map((n, i) => (
        <span key={`${n}${i}`} className={`rounded-full ring-2 ${ring} ${i > 0 ? "-ml-1" : ""}`}><PersonAvatar name={n} size={size} round /></span>
      ))}
      {names.length > shown.length && (
        <span className={`-ml-1 grid place-items-center rounded-full bg-chip text-xs font-semibold text-muted ring-2 ${ring}`} style={{ width: size, height: size }}>+{names.length - shown.length}</span>
      )}
    </span>
  );
}

/** "Owed to you" or "You owe" over everyone, on its tinted tile, one line per currency, with who it's with. */
function OwedTile({ owed, amounts, names }: { owed: boolean; amounts: ByCurrency; names: string[] }) {
  const hue = owed ? "var(--income)" : "var(--credit)";
  return (
    <div className="flex min-w-0 flex-col rounded-[28px] p-4" style={{ background: `color-mix(in srgb, ${hue} 18%, var(--card))` }}>
      <p className="flex items-center gap-2 text-sm font-semibold">
        <span className={`grid size-6 shrink-0 place-items-center rounded-lg ${owed ? "text-income" : "text-credit"}`} style={{ background: `color-mix(in srgb, ${hue} 22%, transparent)` }}><Icon name={owed ? "arrowUp" : "arrowDown"} className="size-4" /></span>
        {owed ? "Owed to you" : "You owe"}
      </p>
      <div className={`mt-1 mb-2 ${owed ? "text-income" : "text-credit"}`}>
        {amounts.size === 0 ? <p className="text-xl font-bold">Nothing</p>
          : [...amounts].map(([c, a], i) => <p key={c} className={i === 0 ? "text-xl font-bold" : "text-sm font-semibold"}><Money amount={a} currency={c} fit={i === 0 ? 10 : 16} /></p>)}
      </div>
      <div className="mt-auto flex justify-end"><Faces names={names} ring="ring-page" /></div>
    </div>
  );
}

/** The pair of them, side by side (HomeLoanSummaryCard.kt). */
export function OwedTiles({ owesYou, youOwe, people }: { owesYou: ByCurrency; youOwe: ByCurrency; people: { name: string; owesYou: ByCurrency; youOwe: ByCurrency }[] }) {
  return (
    <div className="grid grid-cols-2 gap-3">
      <OwedTile owed amounts={owesYou} names={people.filter((p) => p.owesYou.size > 0).map((p) => p.name)} />
      <OwedTile owed={false} amounts={youOwe} names={people.filter((p) => p.youOwe.size > 0).map((p) => p.name)} />
    </div>
  );
}

/** A tappable row in a joined list. */
export const rowLink = "tap flex min-h-18 items-center gap-3 px-3 py-3 -outline-offset-2";
