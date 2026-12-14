"use client";

import { useState } from "react";
import { ConfirmDialog } from "./ConfirmDialog";
import { RowBody, rowClass } from "./ui";

/** Deletes the signed-in member's account and data, after a confirm, then leaves for sign-in. */
export function DeleteAccount() {
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function remove() {
    setBusy(true); setError("");
    try {
      const res = await fetch("/api/account", { method: "DELETE", headers: { "x-pennywise": "1" } });
      const data = (await res.json().catch(() => ({}))) as { error?: string };
      if (res.ok) {
        // A full load, so nothing of theirs stays in the client cache.
        // eslint-disable-next-line @next/next/no-location-assign-relative-destination
        return window.location.assign("/sign-in");
      }
      setError(data.error ?? "That didn't work. Try again.");
    } catch {
      setError("Couldn't reach the server. Try again.");
    }
    setBusy(false);
  }

  return (
    <>
      <button type="button" className={rowClass} aria-haspopup="dialog" onClick={() => { setError(""); setOpen(true); }}>
        <RowBody icon="trash" hue="red" title={<span className="text-error">Delete my account</span>} sub="Your account and all your data on this site, for good" end={null} />
      </button>
      <ConfirmDialog open={open} title="Delete your account?" confirm="Delete my account" busy={busy} error={error}
        onConfirm={() => void remove()} onClose={() => { if (!busy) setOpen(false); }}>
        <p>Your account and everything you imported are removed from this site for good. Your phone and its backups aren&rsquo;t touched.</p>
        <p>To come back later you&rsquo;ll need a new invite.</p>
      </ConfirmDialog>
    </>
  );
}
