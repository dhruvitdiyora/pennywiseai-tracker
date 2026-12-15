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
        className="press glass inline-flex min-h-11 max-w-full min-w-0 items-center gap-2 rounded-full pr-3 pl-4 text-sm">
        <span className="text-muted">{label}</span>
        <span className="min-w-0 truncate font-semibold">{value}</span>
        <Icon name="chevron" className="size-5 text-muted" />
      </button>
      <dialog ref={dialog} aria-label={label} onClose={() => setOpen(false)} onClick={onBackdrop} onKeyDown={keys}
        className="sheet popover">
        <SheetHandle />
        <p className="rounded-type px-5 pb-3 text-[22px] leading-7 font-semibold sm:hidden">{label}</p>
        <div className="space-y-3 p-3 max-sm:px-4 max-sm:pt-0">
          {all.map((g) => (
            <div key={g.label} role="group" aria-label={g.label || label}>
              {g.label && <p className="px-4 pt-1 pb-2 text-sm font-semibold text-muted">{g.label}</p>}
              <div className="rows">
                {g.items.map((i) => (
                  <Link key={i.href + i.text} href={i.href} scroll={false} aria-current={i.current ? "true" : undefined} onClick={() => dialog.current?.close()}
                    className="tap flex min-h-13 items-center justify-between gap-4 px-4 text-[15px] -outline-offset-2 aria-[current=true]:bg-fill aria-[current=true]:font-semibold">
                    {i.text}
                    {i.current && <Icon name="check" />}
                  </Link>
                ))}
              </div>
            </div>
          ))}
        </div>
      </dialog>
    </>
  );
}
