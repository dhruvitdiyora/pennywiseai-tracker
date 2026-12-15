"use client";

import { useEffect, useId, useRef } from "react";
import { Icon } from "./icons";

/** A click on the dialog itself is a click on its backdrop: the content covers the rest. */
export const onBackdrop = (e: React.MouseEvent<HTMLDialogElement>) => { if (e.target === e.currentTarget) e.currentTarget.close(); };

/** The short bar at the top of a bottom sheet, as in the app. Phones only. */
export const SheetHandle = () => <span aria-hidden="true" className="mx-auto mt-3 mb-3 block h-1 w-8 rounded-full bg-muted/60 sm:hidden" />;

/**
 * A form on the page's glass: a bottom sheet on a phone, a dialog on a wider screen (the browser's
 * own <dialog>, so focus stays inside and Escape closes it).
 */
export function Sheet({ open, title, children, onClose }: { open: boolean; title: string; children: React.ReactNode; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  useEffect(() => {
    const d = ref.current;
    if (!d) return;
    if (open && !d.open) d.showModal();
    if (!open && d.open) d.close();
  }, [open]);
  return (
    <dialog ref={ref} onClose={onClose} onClick={onBackdrop} aria-labelledby={titleId} className="sheet">
      <SheetHandle />
      <div className="px-4 pb-5 sm:p-6">
        <div className="mb-3 flex items-center justify-between gap-3 pl-1">
          <h2 id={titleId} className="min-w-0 text-[22px] leading-7 font-semibold">{title}</h2>
          <button type="button" onClick={onClose} aria-label="Close" className="tap -mr-1 grid size-11 shrink-0 place-items-center rounded-full text-muted">
            <Icon name="close" />
          </button>
        </div>
        {children}
      </div>
    </dialog>
  );
}

/** A labelled control in a sheet or form (globals.css, .field): one filled block, the label on top. */
export function Labelled({ label, children, hint }: { label: string; children: React.ReactNode; hint?: string }) {
  return (
    <div className="min-w-0">
      <label className="field"><span className="label">{label}</span>{children}</label>
      {hint && <p className="mt-1.5 px-4 text-xs text-muted">{hint}</p>}
    </div>
  );
}

const switchLook = "relative h-8 w-13 shrink-0 rounded-full bg-high ring-2 ring-outline transition-colors ring-inset after:absolute after:top-1 after:left-1 after:size-6 after:scale-75 after:rounded-full after:bg-outline after:transition-transform";
/** The switch itself, for a row that is a button with its own state. */
export const SwitchMark = ({ on }: { on: boolean }) => (
  <span aria-hidden="true" className={`${switchLook} ${on ? "bg-outline! after:translate-x-5 after:scale-100! after:bg-white!" : ""}`} />
);

/** An on/off switch with its label, the whole row tappable. */
export function Switch({ label, hint, checked, onChange, disabled }: { label: string; hint?: string; checked: boolean; onChange: (v: boolean) => void; disabled?: boolean }) {
  return (
    <label className="flex min-h-12 cursor-pointer items-center gap-4">
      <span className="min-w-0 flex-1">
        <span className="block">{label}</span>
        {hint && <span className="block text-xs text-muted">{hint}</span>}
      </span>
      <input type="checkbox" role="switch" className="peer sr-only" checked={checked} disabled={disabled} onChange={(e) => onChange(e.target.checked)} />
      <span aria-hidden="true"
        className={`${switchLook} peer-checked:bg-outline peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-primary peer-checked:after:translate-x-5 peer-checked:after:scale-100 peer-checked:after:bg-white`} />
    </label>
  );
}

/** The person's local time as the phone writes one ("2026-12-09T14:05:30.123"): the site stamps edits with it. */
export function localNow(d = new Date()): string {
  const p = (n: number, w = 2) => String(n).padStart(w, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}.${p(d.getMilliseconds(), 3)}`;
}

/** Calls one of the site's edit routes; throws the server's message when it says no. */
export async function edit<T = Record<string, unknown>>(url: string, method: string, body: object = {}): Promise<T> {
  let res: Response;
  try {
    res = await fetch(url, {
      method, headers: { "Content-Type": "application/json", "x-pennywise": "1" },
      body: method === "DELETE" ? undefined : JSON.stringify({ ...body, localNow: localNow() }),
    });
  } catch {
    throw new Error("Couldn't reach the server. Try again.");
  }
  const data = (await res.json().catch(() => ({}))) as T & { error?: string };
  if (!res.ok) throw new Error(data.error ?? "That didn't work. Try again.");
  return data;
}

export const errorText = (e: unknown) => (e instanceof Error ? e.message : "That didn't work. Try again.");
