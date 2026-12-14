"use client";

import { useEffect, useRef } from "react";

/** A row of links that scrolls sideways, starting where its current one is in sight. */
export function ScrollRow({ label, className, children }: { label: string; className: string; children: React.ReactNode }) {
  const ref = useRef<HTMLElement>(null);
  useEffect(() => {
    const row = ref.current, on = row?.querySelector<HTMLElement>("[aria-current=true]");
    if (row && on && on.offsetLeft + on.offsetWidth > row.clientWidth) row.scrollLeft = on.offsetLeft - (row.clientWidth - on.offsetWidth) / 2;
  }, []);
  return <nav ref={ref} aria-label={label} data-scroll-x className={`scroll-x relative ${className}`}>{children}</nav>;
}
