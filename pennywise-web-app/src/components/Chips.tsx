import Link from "next/link";
import { Fragment } from "react";
import { ScrollRow } from "./ScrollRow";

const chip = "press inline-flex min-h-9 shrink-0 items-center rounded-[14px] border border-line px-4 text-sm font-semibold whitespace-nowrap text-muted";
/** A choice drawn as one of these chips (a radio button inside its label). */
export const choiceChip = `${chip} cursor-pointer has-checked:rounded-full has-checked:border-fill has-checked:bg-fill has-checked:text-text has-focus-visible:outline-2 has-focus-visible:outline-primary has-disabled:cursor-default has-disabled:opacity-60`;

/**
 * A row of links that switch one setting in the URL, outlined, the current one filled (the app's
 * filter chips). It scrolls sideways on a narrow screen rather than wrapping into a block; each
 * link is 44px tall to the finger. [label] names the group for screen readers.
 */
type ChipItem = { href: string; text: string; current: boolean };

function ChipLink({ item: i }: { item: ChipItem }) {
  return (
    <Link href={i.href} aria-current={i.current ? "true" : undefined} scroll={false} className="group inline-flex min-h-11 shrink-0 items-center">
      <span className={`${chip} group-aria-[current=true]:rounded-full group-aria-[current=true]:border-fill group-aria-[current=true]:bg-fill group-aria-[current=true]:text-text`}>{i.text}</span>
    </Link>
  );
}

export function Chips({ label, items }: { label: string; items: ChipItem[] }) {
  if (items.length < 2) return null;
  return (
    <ScrollRow label={label} className="-mx-4 flex min-w-0 items-center gap-2 px-4">
      {items.map((i) => <ChipLink key={i.href + i.text} item={i} />)}
    </ScrollRow>
  );
}

/**
 * Several filters in one row that scrolls sideways, so a phone keeps its height for the list: each
 * group named for screen readers, a thin rule between groups. A group of one chip is a switch.
 */
export function ChipRow({ label, groups }: { label: string; groups: { label: string; items: ChipItem[] }[] }) {
  const shown = groups.filter((g) => g.items.length > 0);
  return (
    <ScrollRow label={label} className="-mx-4 flex min-w-0 items-center gap-2 px-4">
      {shown.map((g, n) => (
        <Fragment key={g.label}>
          {n > 0 && <span aria-hidden="true" className="h-6 w-px shrink-0 bg-line" />}
          <span role="group" aria-label={g.label} className="flex shrink-0 items-center gap-2">
            {g.items.map((i) => <ChipLink key={i.href + i.text} item={i} />)}
          </span>
        </Fragment>
      ))}
    </ScrollRow>
  );
}

/** The app's segmented switch: every choice in one tonal bar, the current one raised. */
export function Segments({ label, items }: { label: string; items: { href: string; text: string; current: boolean; name?: string }[] }) {
  return (
    <nav aria-label={label} className="flex rounded-[18px] bg-high p-1.5">
      {items.map((i) => (
        <Link key={i.href + i.text} href={i.href} scroll={false} aria-current={i.current ? "true" : undefined} aria-label={i.name}
          className="inline-flex min-h-11 min-w-11 flex-auto items-center justify-center rounded-[13px] px-1.5 text-center text-sm font-medium text-muted aria-[current=true]:bg-fill aria-[current=true]:font-semibold aria-[current=true]:text-text">
          {i.text}
        </Link>
      ))}
    </nav>
  );
}
