"use client";

import { useEffect, useRef } from "react";

/**
 * The bar at the top of a page (globals.css, .bar). It tells the stylesheet how far the page has
 * scrolled past [start], the point where the big title begins to leave, as --k from 0 to 1. The
 * small title repeats the page's heading, so screen readers skip it. An [overlay] bar (Home's)
 * takes no room and is not there at all until the page has scrolled.
 */
export function PageBar({ title, start, children, overlay = false, actions = true }: {
  title: string; start: number; children?: React.ReactNode; overlay?: boolean;
  /** Buttons on the right, which the small title keeps clear of. */
  actions?: boolean;
}) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    let frame = 0;
    const set = () => {
      frame = 0;
      const k = Math.min(1, Math.max(0, (scrollY - start) / 24));
      ref.current?.style.setProperty("--k", String(k));
      if (overlay) ref.current?.toggleAttribute("inert", k < 0.5);
    };
    const onScroll = () => { frame ||= requestAnimationFrame(set); };
    set();
    addEventListener("scroll", onScroll, { passive: true });
    return () => { removeEventListener("scroll", onScroll); cancelAnimationFrame(frame); };
  }, [start, overlay]);
  return (
    <div ref={ref} className={`bar ${overlay ? "bar-over" : ""}`} inert={overlay}>
      <div className="relative flex h-14 items-center gap-2">
        {children}
        <span aria-hidden="true" className={`bar-title rounded-type pointer-events-none absolute ${actions ? "inset-x-26" : "inset-x-14"} truncate text-center text-lg font-semibold min-[360px]:text-xl`}>{title}</span>
      </div>
    </div>
  );
}
