"use client";

import Link from "next/link";
import { useCallback, useEffect, useRef, useState } from "react";
import { Icon } from "./icons";
import { placeMenu } from "./place-menu";
import { SheetHandle, onBackdrop } from "./Sheet";

export interface MenuItem { href: string; text: string; current: boolean }

/**
 * A pill that opens a short list of links, each switching one setting in the URL (profile,
 * currency). The list is a bottom sheet on a phone and a popover beside the pill on a wider
 * screen. Either way it's the browser's modal <dialog>: focus stays in it, and Escape or a tap
 * outside closes it and gives the focus back.
 */
export function Menu({ label, value, items, groups }: { label: string; value: string; items?: MenuItem[]; groups?: { label: string; items: MenuItem[] }[] }) {
  const button = useRef<HTMLButtonElement>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  const [open, setOpen] = useState(false);

  const place = useCallback(() => {
    const d = dialog.current, b = button.current;
    if (!d || !b) return;
    d.removeAttribute("style");
    if (innerWidth < 640) return; // a sheet: the stylesheet places it
    const p = placeMenu(b.getBoundingClientRect(), { width: d.offsetWidth, height: d.offsetHeight }, { width: document.documentElement.clientWidth, height: innerHeight });
    Object.assign(d.style, { left: `${p.left}px`, top: `${p.top}px`, width: `${p.width}px`, maxHeight: `${p.maxHeight}px` });
  }, []);
  useEffect(() => {
    if (!open) return;
    addEventListener("resize", place);
    return () => removeEventListener("resize", place);
  }, [open, place]);

  function show() {
    const d = dialog.current;
    if (!d || d.open) return;
    d.showModal();
    place();
    d.querySelector<HTMLElement>("[aria-current=true]")?.focus({ preventScroll: true });
    setOpen(true);
  }
  function keys(e: React.KeyboardEvent<HTMLDialogElement>) {
    const step = e.key === "ArrowDown" ? 1 : e.key === "ArrowUp" ? -1 : 0;
    if (!step) return;
    e.preventDefault();
    const links = [...e.currentTarget.querySelectorAll<HTMLElement>("a")];
    links[(links.indexOf(document.activeElement as HTMLElement) + step + links.length) % links.length]?.focus();
  }

  const all = groups ?? [{ label: "", items: items ?? [] }];
  return (
    <>
      <button ref={button} type="button" aria-haspopup="dialog" aria-expanded={open} onClick={show}
        className="glass inline-flex min-h-11 cursor-pointer items-center gap-2 rounded-full pr-3 pl-4 text-sm">
        <span className="text-muted">{label}</span>
        <span className="font-semibold">{value}</span>
        <Icon name="chevron" className="size-4 text-muted" />
      </button>
      <dialog ref={dialog} aria-label={label} onClose={() => setOpen(false)} onClick={onBackdrop} onKeyDown={keys}
        className="sheet popover bg-card text-text">
        <SheetHandle />
        <p className="px-5 pb-2 text-lg font-semibold sm:hidden">{label}</p>
        <div className="p-2 max-sm:px-4">
          {all.map((g) => (
            <div key={g.label} role="group" aria-label={g.label || label} className="not-first:mt-1 not-first:border-t not-first:border-line not-first:pt-1">
              {g.label && <p className="px-3 pt-2 pb-1 text-xs font-medium text-muted">{g.label}</p>}
              {g.items.map((i) => (
                <Link key={i.href + i.text} href={i.href} scroll={false} aria-current={i.current ? "true" : undefined} onClick={() => dialog.current?.close()}
                  className="flex min-h-12 items-center justify-between gap-4 rounded-2xl px-3 text-sm hover:bg-high aria-[current=true]:font-semibold aria-[current=true]:text-primary">
                  {i.text}
                  {i.current && <span aria-hidden="true">✓</span>}
                </Link>
              ))}
            </div>
          ))}
        </div>
      </dialog>
    </>
  );
}
