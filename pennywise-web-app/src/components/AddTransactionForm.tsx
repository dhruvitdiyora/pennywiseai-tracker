"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { Labelled, edit, errorText, inputClass, localNow } from "./Sheet";
import { Button, Card } from "./ui";

export interface AddOptions {
  baseCurrency: string;
  currencies: string[];
  accounts: { key: string; bankName: string; last4: string; currency: string; label: string }[];
  categories: { name: string; isIncome: boolean }[];
}

const TYPES = [["EXPENSE", "Expense"], ["INCOME", "Income"], ["CREDIT", "Card spend"], ["INVESTMENT", "Investment"]] as const;

/**
 * The phone's Add screen, for one transaction: amount and its currency (the user's own, the base
 * currency first), type, merchant, category, when, account and note. The amount shows as typed,
 * as on the phone's Add screen: it is what the person is entering.
 */
export function AddTransactionForm({ options, syncOn }: { options: AddOptions; syncOn: boolean }) {
  const router = useRouter();
  const [type, setType] = useState<(typeof TYPES)[number][0]>("EXPENSE");
  const [currency, setCurrency] = useState(options.baseCurrency);
  const [account, setAccount] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const whenRef = useRef<HTMLInputElement>(null);
  // Now, on the browser's own clock: the server renders before it knows the person's time zone.
  useEffect(() => { if (whenRef.current && !whenRef.current.value) whenRef.current.value = localNow().slice(0, 16); }, []);
  const categories = options.categories.filter((c) => (type === "INCOME" ? c.isIncome : !c.isIncome));
  const shown = categories.length ? categories : options.categories;
  const accounts = options.accounts.filter((a) => a.currency === currency);

  async function submit(form: FormData) {
    setBusy(true); setError("");
    try {
      const { id } = await edit<{ id: number }>("/api/edits/transactions", "POST", {
        amount: String(form.get("amount") ?? ""), currency, type, merchant: String(form.get("merchant") ?? ""),
        category: String(form.get("category") ?? ""), dateTime: String(form.get("dateTime") ?? ""), account: account || null, note: String(form.get("note") ?? ""),
      });
      router.push(`/transactions/${id}`);
      router.refresh();
    } catch (e) { setError(errorText(e)); setBusy(false); }
  }

  return (
    <Card className="max-w-2xl">
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); void submit(new FormData(e.currentTarget)); }}>
        <fieldset>
          <legend className="text-sm text-muted">Type</legend>
          <div className="mt-1 flex flex-wrap gap-1.5">
            {TYPES.map(([value, label]) => (
              <label key={value} className="glass inline-flex min-h-10 cursor-pointer items-center rounded-full px-4 text-sm text-muted has-checked:bg-primary has-checked:font-semibold has-checked:text-on-primary has-focus-visible:outline-2 has-focus-visible:outline-primary">
                <input type="radio" name="type" value={value} checked={type === value} onChange={() => setType(value)} className="sr-only" />
                {label}
              </label>
            ))}
          </div>
        </fieldset>
        <div className="grid grid-cols-[minmax(0,1fr)_7rem] gap-3">
          <Labelled label="Amount">
            <input name="amount" required inputMode="decimal" autoComplete="off" pattern="\d*[.,]?\d{0,8}" placeholder="0.00" className={`${inputClass} text-lg tabular-nums`}
              onInput={(e) => { const i = e.currentTarget; i.value = i.value.replace(",", "."); }} />
          </Labelled>
          <Labelled label="Currency">
            <select className={inputClass} value={currency} onChange={(e) => { setCurrency(e.target.value); setAccount(""); }}>
              {options.currencies.map((c) => <option key={c} value={c}>{c}</option>)}
            </select>
          </Labelled>
        </div>
        <Labelled label="Merchant" hint="Left empty, the category's name is used.">
          <input name="merchant" maxLength={200} autoComplete="off" className={inputClass} />
        </Labelled>
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Labelled label="Category">
            <select name="category" required className={inputClass} key={type}>
              {shown.map((c) => <option key={c.name} value={c.name}>{c.name}</option>)}
            </select>
          </Labelled>
          <Labelled label="Date and time">
            <input ref={whenRef} name="dateTime" type="datetime-local" required className={inputClass} />
          </Labelled>
        </div>
        <Labelled label="Account" hint={options.accounts.length > 0 && accounts.length === 0 ? `None of your accounts is in ${currency}.` : undefined}>
          <select className={inputClass} value={account} onChange={(e) => setAccount(e.target.value)}>
            <option value="">No account (manual entry)</option>
            {accounts.map((a) => <option key={a.key} value={a.key}>{a.label}</option>)}
          </select>
        </Labelled>
        <Labelled label="Note (optional)">
          <textarea name="note" maxLength={2000} className={`${inputClass} min-h-20 py-3`} />
        </Labelled>
        <p className="text-xs text-muted">{syncOn && "It shows here at once and reaches your phone at its next sync. "}With an account picked, that account&rsquo;s balance moves too.</p>
        <p role="alert" className="text-sm text-error empty:hidden">{error}</p>
        <div className="flex flex-wrap justify-end gap-3">
          <Button type="button" tone="plain" disabled={busy} onClick={() => router.back()}>Cancel</Button>
          <Button type="submit" disabled={busy}>{busy ? "Adding…" : "Add transaction"}</Button>
        </div>
      </form>
    </Card>
  );
}
