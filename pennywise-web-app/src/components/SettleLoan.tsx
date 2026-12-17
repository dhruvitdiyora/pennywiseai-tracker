"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmDialog } from "./ConfirmDialog";
import { edit, errorText } from "./Sheet";
import { Button } from "./ui";

/**
 * Settle one loan, as the phone's loan page does (`LoanRepository.settleLoan`): it is closed and
 * anything still unpaid on it is forgiven. A loan holds every split share and bill paid for you in
 * its currency with that person, so the confirm names the other bills it settles too. Amounts come
 * formatted (masked while amounts are hidden). [seen]: the loan's `updatedAt`, so a loan changed
 * since the page loaded is refused.
 */
export function SettleLoan({ loanId, seen, name, what, left, others, label = "Settle" }: {
  loanId: number; seen: string | null; name: string;
  /** The loan or bill, e.g. "You lent ₹500" or "Their share of Example Cafe". */
  what: string;
  /** What is still open on the loan, e.g. "₹300". */
  left: string;
  /** The other bills on the same loan, which are settled with it. */
  others: string[];
  label?: string;
}) {
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function settle() {
    setBusy(true); setError("");
    try {
      await edit(`/api/edits/loans/${loanId}/settle`, "POST", { seen });
      setOpen(false);
      router.refresh();
    } catch (e) { setError(errorText(e)); }
    setBusy(false);
  }
  return (
    <>
      <Button type="button" tone="plain" className="min-h-9! px-4!" aria-label={`${label}: ${what}`} onClick={() => { setError(""); setOpen(true); }}>{label}</Button>
      <ConfirmDialog open={open} title={`Settle this loan with ${name}?`} confirm="Settle" busy={busy} busyLabel="Settling…" error={error}
        onConfirm={() => void settle()} onClose={() => { if (!busy) setOpen(false); }}>
        <p><span className="font-semibold text-text">{what}</span>, with <span className="font-semibold text-text">{left}</span> still open.</p>
        <p>It will be marked as settled. What is still unpaid on it is forgiven.</p>
        {others.length > 0 && (
          <p>This loan also holds {others.length === 1 ? "another bill" : `${others.length} other bills`}, settled with it: <span className="font-semibold text-text">{others.join(" · ")}</span>.</p>
        )}
        <p>Your phone gets the change on its next sync.</p>
      </ConfirmDialog>
    </>
  );
}
