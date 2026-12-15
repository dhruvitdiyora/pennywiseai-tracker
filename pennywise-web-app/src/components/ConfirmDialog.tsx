"use client";

import { useEffect, useId, useRef } from "react";
import { Button } from "./ui";

/**
 * A modal "are you sure?" on the page's glass (the browser's own <dialog>, so focus stays
 * inside and Escape closes it). [onConfirm] runs the action; the dialog stays open while it does.
 */
export function ConfirmDialog({ open, title, children, confirm, busy, busyLabel = "Deleting…", error, onConfirm, onClose }: {
  open: boolean; title: string; children: React.ReactNode; confirm: string; busy: boolean; busyLabel?: string; error?: string;
  onConfirm: () => void; onClose: () => void;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  useEffect(() => {
    const d = ref.current;
    if (!d) return;
    if (open && !d.open) d.showModal();
    if (!open && d.open) d.close();
  }, [open]);
  return (
    <dialog ref={ref} onClose={onClose} aria-labelledby={titleId} className="sheet confirm">
      <div className="p-6">
        <h2 id={titleId} className="text-2xl leading-8 font-semibold break-words">{title}</h2>
        <div className="mt-2 space-y-2 text-sm text-muted">{children}</div>
        <p role="alert" className="mt-3 text-sm text-error empty:hidden">{error}</p>
        <div className="mt-6 flex flex-wrap justify-end gap-3">
          <Button type="button" tone="plain" disabled={busy} onClick={onClose} autoFocus>Cancel</Button>
          <Button type="button" tone="danger" disabled={busy} onClick={onConfirm}>{busy ? busyLabel : confirm}</Button>
        </div>
      </div>
    </dialog>
  );
}
