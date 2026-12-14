"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { CURRENCIES } from "@/core/format";
import { Icon } from "./icons";
import { Labelled, Sheet, edit, errorText } from "./Sheet";
import { Button, buttonClass, roundClass } from "./ui";

const TYPES = [["SAVINGS", "Savings"], ["CURRENT", "Current"], ["CREDIT", "Credit card"], ["CASH", "Cash"], ["WALLET", "Wallet"]] as const;

/** Adds an account kept by hand: the phone's Add account, with its usual kinds. "round" is the button in a page's bar. */
export function AddAccount({ currency, tone = "primary" }: { currency: string; tone?: "primary" | "plain" | "round" }) {
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const [type, setType] = useState<(typeof TYPES)[number][0]>("SAVINGS");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const ownNumber = type !== "CASH" && type !== "WALLET";

  async function submit(form: FormData) {
    setBusy(true); setError("");
    const field = (name: string) => String(form.get(name) ?? "");
    try {
      await edit("/api/edits/accounts", "POST", {
        type, bankName: field("bankName"), last4: ownNumber ? field("last4") : "", balance: field("balance"), currency: field("currency"),
      });
      setOpen(false);
      router.refresh();
    } catch (e) { setError(errorText(e)); }
    setBusy(false);
  }

  return (
    <>
      <button type="button" aria-label={tone === "round" ? "Add account" : undefined} title={tone === "round" ? "Add account" : undefined} aria-haspopup="dialog"
        onClick={() => { setError(""); setOpen(true); }} className={tone === "round" ? roundClass : buttonClass(tone)}>
        <Icon name="plus" className={tone === "round" ? "size-6" : ""} />{tone !== "round" && "Add account"}
      </button>
      <Sheet open={open} title="Add account" onClose={() => setOpen(false)}>
        {open && (
          <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); void submit(new FormData(e.currentTarget)); }}>
            <Labelled label="Kind">
              <select value={type} onChange={(e) => setType(e.target.value as typeof type)}>
                {TYPES.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
              </select>
            </Labelled>
            <Labelled label={ownNumber ? "Bank name" : "Name"}>
              <input name="bankName" required maxLength={60} autoComplete="off" placeholder={type === "CASH" ? "Cash" : undefined} />
            </Labelled>
            {ownNumber && (
              <Labelled label={type === "CREDIT" ? "Last 4 digits of the card" : "Last 4 digits of the account"}>
                <input name="last4" required inputMode="numeric" pattern="\d{4}" maxLength={4} autoComplete="off" className="tabular-nums" />
              </Labelled>
            )}
            <div className="grid grid-cols-[minmax(0,1fr)_7rem] gap-3">
              <Labelled label={type === "CREDIT" ? "Owed now" : "Balance now"}>
                <input name="balance" required inputMode="decimal" autoComplete="off" pattern="-?\d+([.,]\d{1,8})?" placeholder="0.00" className="tabular-nums"
                  onInput={(e) => { const i = e.currentTarget; i.value = i.value.replace(",", "."); }} />
              </Labelled>
              <Labelled label="Currency">
                <select name="currency" defaultValue={currency}>
                  {CURRENCIES.map((c) => <option key={c} value={c}>{c}</option>)}
                </select>
              </Labelled>
            </div>
            <p className="px-4 text-xs text-muted">Pick it when you add a transaction and its balance moves by itself.</p>
            <p role="alert" className="text-sm text-error empty:hidden">{error}</p>
            <div className="flex flex-wrap justify-end gap-2 pt-1">
              <Button type="button" tone="plain" disabled={busy} onClick={() => setOpen(false)}>Cancel</Button>
              <Button type="submit" disabled={busy}>{busy ? "Adding…" : "Add account"}</Button>
            </div>
          </form>
        )}
      </Sheet>
    </>
  );
}
