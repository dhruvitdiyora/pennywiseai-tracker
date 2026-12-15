"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { choiceChip } from "./Chips";
import { Icon } from "./icons";
import { edit, errorText, localNow } from "./Sheet";
import { Button, roundClass } from "./ui";

export interface AddOptions {
  baseCurrency: string;
  currencies: string[];
  accounts: { key: string; bankName: string; last4: string; currency: string; label: string }[];
  categories: { name: string; isIncome: boolean }[];
}

const SPENT = [["EXPENSE", "Expense"], ["CREDIT", "Card spend"], ["INVESTMENT", "Investment"]] as const;
type Type = (typeof SPENT)[number][0] | "INCOME";
type Day = "today" | "yesterday" | "other";

/** Now, or the same time yesterday, as a datetime-local field writes it, on the browser's own clock. */
const at = (daysAgo: number) => { const d = new Date(); d.setDate(d.getDate() - daysAgo); return localNow(d).slice(0, 16); };

/** The way out of a page that is a sheet: back to where it was opened from. */
export function CloseButton({ fallback }: { fallback: string }) {
  const router = useRouter();
  return <button type="button" aria-label="Close" title="Close" className={roundClass} onClick={() => { if (history.length > 1) router.back(); else router.push(fallback); }}><Icon name="close" /></button>;
}

const half = "press flex min-h-12 flex-1 cursor-pointer items-center justify-center gap-2 rounded-lg bg-card text-[15px] font-semibold text-muted first:rounded-l-full last:rounded-r-full has-checked:rounded-full has-checked:bg-fill has-checked:text-text has-focus-visible:outline-2 has-focus-visible:outline-primary";

/**
 * The phone's Add sheet, for one transaction: spent or received, the day, then amount and its
 * currency (the user's own, the base currency first), place, category and account, with the kind
 * of spending and a note behind "More details". The amount shows as typed, as on the phone: it is
 * what the person is entering.
 */
export function AddTransactionForm({ options, syncOn }: { options: AddOptions; syncOn: boolean }) {
  const router = useRouter();
  const [type, setType] = useState<Type>("EXPENSE");
  const [day, setDay] = useState<Day>("today");
  const [currency, setCurrency] = useState(options.baseCurrency);
  const [account, setAccount] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const whenRef = useRef<HTMLInputElement>(null);
  // Now, on the browser's own clock: the server renders before it knows the person's time zone.
  useEffect(() => { if (whenRef.current && !whenRef.current.value) whenRef.current.value = at(0); }, []);
  const received = type === "INCOME";
  const categories = options.categories.filter((c) => (received ? c.isIncome : !c.isIncome));
  const shown = categories.length ? categories : options.categories;
  const accounts = options.accounts.filter((a) => a.currency === currency);

  function pickDay(d: Day) {
    setDay(d);
    if (whenRef.current && d !== "other") whenRef.current.value = at(d === "today" ? 0 : 1);
    if (d === "other") requestAnimationFrame(() => whenRef.current?.focus());
  }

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

  const lead = "pointer-events-none grid w-6 shrink-0 place-items-center text-muted";
  return (
    <form className="max-w-xl space-y-4" onSubmit={(e) => { e.preventDefault(); void submit(new FormData(e.currentTarget)); }}>
      <fieldset>
        <legend className="sr-only">Spent or received</legend>
        <div className="flex gap-0.5">
          {([[false, "Spent"], [true, "Received"]] as const).map(([v, label]) => (
            <label key={label} className={half}>
              <input type="radio" name="side" className="sr-only" checked={received === v} onChange={() => setType(v ? "INCOME" : "EXPENSE")} />
              {received === v && <Icon name="check" />}{label}
            </label>
          ))}
        </div>
      </fieldset>

      <fieldset>
        <legend className="sr-only">Date</legend>
        <div className="flex flex-wrap gap-2">
          {([["today", "Today"], ["yesterday", "Yesterday"], ["other", "Other date"]] as const).map(([v, label]) => (
            <label key={v} className={`${choiceChip} min-h-11 gap-2`}>
              <input type="radio" name="day" className="sr-only" checked={day === v} onChange={() => pickDay(v)} />
              {v === "other" && <Icon name="calendar" className="-ml-1 size-[18px]" />}{label}
            </label>
          ))}
        </div>
      </fieldset>
      <label className={`field bg-card! ${day === "other" ? "" : "hidden"}`}><span className="label">Date and time</span><input ref={whenRef} name="dateTime" type="datetime-local" required /></label>

      <div className="rows">
        <div className="field flex items-center gap-3">
          <label className="min-w-0 flex-1">
            <span className="label block text-xs text-muted">Amount</span>
            <input name="amount" required autoFocus inputMode="decimal" autoComplete="off" pattern="\d*[.,]?\d{0,8}" placeholder="0" className="min-h-11! text-[32px]! leading-10! font-bold tabular-nums"
              onInput={(e) => { const i = e.currentTarget; i.value = i.value.replace(",", "."); }} />
          </label>
          <label className="relative shrink-0 rounded-full bg-fill">
            <span className="sr-only">Currency</span>
            <select className="min-h-11! rounded-full bg-(image:--chevron) bg-[length:20px] bg-[position:right_10px_center] bg-no-repeat py-2 pr-8! pl-4 text-sm! font-semibold" value={currency} onChange={(e) => { setCurrency(e.target.value); setAccount(""); }}>
              {options.currencies.map((c) => <option key={c} value={c}>{c}</option>)}
            </select>
          </label>
        </div>
        <div className="field flex items-center gap-3">
          <span className={lead}><Icon name="shop" className="size-6" /></span>
          <label className="min-w-0 flex-1"><span className="sr-only">Where (optional). Left empty, the category&rsquo;s name is used.</span>
            <input name="merchant" maxLength={200} autoComplete="off" placeholder={received ? "From whom? (optional)" : "Where? (optional)"} className="min-h-11!" />
          </label>
        </div>
        <div className="field flex items-center gap-3 bg-none!">
          <span className={lead}><Icon name="grid" className="size-6" /></span>
          <label className="field-select min-w-0 flex-1"><span className="label block text-xs text-muted">Category</span>
            <select name="category" required key={received ? "in" : "out"}>{shown.map((c) => <option key={c.name} value={c.name}>{c.name}</option>)}</select>
          </label>
        </div>
        <div className="field flex items-center gap-3 bg-none!">
          <span className={lead}><Icon name="bank" className="size-6" /></span>
          <label className="field-select min-w-0 flex-1"><span className="label block text-xs text-muted">Account</span>
            <select value={account} onChange={(e) => setAccount(e.target.value)}>
              <option value="">No account</option>
              {accounts.map((a) => <option key={a.key} value={a.key}>{a.label}</option>)}
            </select>
          </label>
        </div>
      </div>
      <p className="px-4 text-xs text-muted">
        {options.accounts.length > 0 && accounts.length === 0 ? `None of your accounts is in ${currency}. ` : "With an account picked, its balance moves too. "}
        {syncOn && "It shows here at once and reaches your phone at its next sync."}
      </p>

      <details className="fold group">
        <summary className="tap flex min-h-13 items-center rounded-full bg-card px-5 font-medium">More details<Icon name="chevron" className="ml-auto size-6 transition-transform group-open:rotate-180" /></summary>
        <div className="space-y-3 pt-3">
          {!received && (
            <fieldset>
              <legend className="px-1 pb-2 text-sm text-muted">Kind of spending</legend>
              <div className="flex flex-wrap gap-2">
                {SPENT.map(([v, label]) => (
                  <label key={v} className={`${choiceChip} min-h-11`}><input type="radio" name="kind" className="sr-only" checked={type === v} onChange={() => setType(v)} />{label}</label>
                ))}
              </div>
            </fieldset>
          )}
          <label className="field bg-card!"><span className="label">Note</span><textarea name="note" maxLength={2000} className="min-h-16!" /></label>
        </div>
      </details>

      <p role="alert" className="px-2 text-sm text-error empty:hidden">{error}</p>
      <div className="sticky bottom-0 z-10 -mx-4 bg-linear-to-t from-page from-70% to-transparent px-4 pt-6 pb-4 lg:static lg:mx-0 lg:bg-none lg:p-0">
        <Button type="submit" disabled={busy} className="min-h-13 w-full text-base">{busy ? "Adding…" : "Add transaction"}</Button>
      </div>
    </form>
  );
}
