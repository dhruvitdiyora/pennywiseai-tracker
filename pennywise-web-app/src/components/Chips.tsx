import Link from "next/link";

/**
 * A row of links that switch one setting in the URL; the current one is filled. It scrolls
 * sideways on a narrow screen rather than wrapping into a block. [label] names the group
 * for screen readers, and is shown only when [showLabel].
 */
export function Chips({ label, items, showLabel = false }: { label: string; items: { href: string; text: string; current: boolean }[]; showLabel?: boolean }) {
  if (items.length < 2) return null;
  return (
    <nav aria-label={label} className="-mx-1 flex min-w-0 items-center gap-1.5 overflow-x-auto px-1 py-0.5 [scrollbar-width:none]">
      {showLabel && <span className="mr-1 shrink-0 text-sm text-muted">{label}</span>}
      {items.map((i) => (
        <Link key={i.href + i.text} href={i.href} aria-current={i.current ? "true" : undefined} scroll={false}
          className="glass inline-flex min-h-10 shrink-0 items-center rounded-full px-4 text-sm whitespace-nowrap text-muted transition-colors hover:text-text aria-[current=true]:bg-primary aria-[current=true]:font-semibold aria-[current=true]:text-on-primary">
          {i.text}
        </Link>
      ))}
    </nav>
  );
}
