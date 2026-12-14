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
    <dialog ref={ref} onClose={onClose} onClick={onBackdrop} aria-labelledby={titleId} className="sheet bg-card text-text">
      <SheetHandle />
      <div className="px-5 pb-5 sm:p-6">
        <div className="mb-4 flex items-center justify-between gap-3">
          <h2 id={titleId} className="text-lg font-semibold">{title}</h2>
          <button type="button" onClick={onClose} aria-label="Close"
            className="-mr-2 grid size-11 cursor-pointer place-items-center rounded-full text-muted hover:bg-[color-mix(in_srgb,var(--text)_8%,transparent)]">
            <span className="rotate-45"><Icon name="plus" /></span>
          </button>
        </div>
        {children}
      </div>
    </dialog>
  );
}

/** A labelled control in a sheet or form. */
export function Labelled({ label, children, hint }: { label: string; children: React.ReactNode; hint?: string }) {
  return (
    <label className="block min-w-0">
      <span className="text-sm text-muted">{label}</span>
      {children}
      {hint && <span className="mt-1 block text-xs text-muted">{hint}</span>}
    </label>
  );
}

export const inputClass = "mt-1 block min-h-12 w-full min-w-0 rounded-2xl border border-line bg-[color-mix(in_srgb,var(--card)_70%,transparent)] px-4 text-text";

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
        className="relative h-8 w-13 shrink-0 rounded-full bg-high ring-1 ring-line transition-colors peer-checked:bg-primary peer-checked:ring-primary peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-primary after:absolute after:top-1 after:left-1 after:size-6 after:rounded-full after:bg-muted after:transition-transform peer-checked:after:translate-x-5 peer-checked:after:bg-on-primary" />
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
