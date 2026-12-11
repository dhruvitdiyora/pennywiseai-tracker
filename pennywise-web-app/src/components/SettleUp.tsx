"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmDialog } from "./ConfirmDialog";
import { edit, errorText } from "./Sheet";
import { Button } from "./ui";

/**
 * Settle up with a person, as on the phone: every open loan with them is closed, and anything
 * still unpaid is forgiven. [balances] is what is open, already formatted per currency.
 */
export function SettleUp({ personKey, name, balances }: { personKey: string; name: string; balances: string[] }) {
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function settle() {
    setBusy(true); setError("");
    try {
      await edit("/api/edits/people/settle", "POST", { key: personKey });
      setOpen(false);
      router.refresh();
    } catch (e) { setError(errorText(e)); }
    setBusy(false);
  }
  return (
    <>
      <Button type="button" onClick={() => { setError(""); setOpen(true); }}>Settle up</Button>
      <ConfirmDialog open={open} title={`Settle up with ${name}?`} confirm="Settle up" busy={busy} busyLabel="Settling…" error={error}
        onConfirm={() => void settle()} onClose={() => { if (!busy) setOpen(false); }}>
        <p>All open loans with {name} will be marked as settled. Any amount still unpaid is forgiven.</p>
        {balances.length > 0 && <p>Open now: <span className="font-semibold text-text">{balances.join(" · ")}</span></p>}
        <p>Your phone gets the change on its next sync.</p>
      </ConfirmDialog>
    </>
  );
}
