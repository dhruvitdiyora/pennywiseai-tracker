"use client";

import Link from "next/link";
import { usePathname, useSearchParams } from "next/navigation";
import { useEffect, useRef } from "react";
import { Icon } from "./icons";

export interface MenuItem { href: string; text: string; current: boolean }

/**
 * A pill that opens a short list of links, each switching one setting in the URL
 * (profile, currency). It closes when a link is followed, on Escape and on a click outside.
 */
export function Menu({ label, value, items, groups }: { label: string; value: string; items?: MenuItem[]; groups?: { label: string; items: MenuItem[] }[] }) {
  const ref = useRef<HTMLDetailsElement>(null);
  const path = usePathname();
  const query = useSearchParams().toString();
  useEffect(() => { if (ref.current) ref.current.open = false; }, [path, query]);
  useEffect(() => {
    const close = (e: Event) => {
      const d = ref.current;
      if (!d?.open) return;
      if (e instanceof KeyboardEvent ? e.key === "Escape" : !d.contains(e.target as Node)) {
        d.open = false;
        if (e instanceof KeyboardEvent) d.querySelector("summary")?.focus();
      }
    };
    document.addEventListener("click", close);
    document.addEventListener("keydown", close);
    return () => { document.removeEventListener("click", close); document.removeEventListener("keydown", close); };
  }, []);
  const all = groups ?? [{ label: "", items: items ?? [] }];
  return (
    <details ref={ref} className="relative">
      <summary className="glass flex min-h-11 cursor-pointer list-none items-center gap-2 rounded-full pr-3 pl-4 text-sm [&::-webkit-details-marker]:hidden">
        <span className="text-muted">{label}</span>
        <span className="font-semibold">{value}</span>
        <Icon name="chevron" className="size-4 text-muted" />
      </summary>
      <div className="absolute right-0 z-30 mt-2 w-max min-w-56 max-w-[80vw] rounded-3xl bg-card p-2 shadow-xl shadow-black/20 ring-1 ring-line/60">
        {all.map((g) => (
          <div key={g.label} role="group" aria-label={g.label || label} className="not-first:mt-1 not-first:border-t not-first:border-line not-first:pt-1">
            {g.label && <p className="px-3 pt-2 pb-1 text-xs font-medium text-muted">{g.label}</p>}
            {g.items.map((i) => (
              <Link key={i.href + i.text} href={i.href} scroll={false} aria-current={i.current ? "true" : undefined}
                className="flex min-h-11 items-center justify-between gap-4 rounded-2xl px-3 text-sm hover:bg-high aria-[current=true]:font-semibold aria-[current=true]:text-primary">
                {i.text}
                {i.current && <span aria-hidden="true">✓</span>}
              </Link>
            ))}
          </div>
        ))}
      </div>
    </details>
  );
}
