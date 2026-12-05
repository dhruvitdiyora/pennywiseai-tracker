import Link from "next/link";

/** A row of links that switch one setting in the URL; the current one is marked. */
export function Chips({ label, items }: { label: string; items: { href: string; text: string; current: boolean }[] }) {
  if (items.length < 2) return null;
  return (
    <nav aria-label={label} className="flex min-w-0 flex-wrap items-center gap-1.5">
      <span className="mr-1 text-sm text-muted">{label}</span>
      {items.map((i) => (
        <Link key={i.href + i.text} href={i.href} aria-current={i.current ? "true" : undefined} scroll={false}
          className="inline-flex min-h-9 items-center rounded-full bg-high px-3 text-sm text-muted aria-[current=true]:bg-primary aria-[current=true]:font-medium aria-[current=true]:text-on-primary">
          {i.text}
        </Link>
      ))}
    </nav>
  );
}
