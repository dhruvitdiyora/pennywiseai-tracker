"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmDialog } from "./ConfirmDialog";
import { Icon } from "./icons";
import { Labelled, Sheet, Switch, edit, errorText, inputClass } from "./Sheet";
import { Button } from "./ui";

export interface EditableTransaction { id: number; category: string; description: string | null; excludedFromAnalytics: boolean }

const pill = "glass inline-flex min-h-11 cursor-pointer items-center gap-2 rounded-full px-4 text-sm font-medium";

/** A transaction's Edit sheet (category, note, "exclude from analytics") and Move to trash. */
export function TransactionEdit({ tx, categories }: { tx: EditableTransaction; categories: string[] }) {
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const [category, setCategory] = useState(tx.category);
  const [note, setNote] = useState(tx.description ?? "");
  const [excluded, setExcluded] = useState(tx.excludedFromAnalytics);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [trashing, setTrashing] = useState(false);
  const options = categories.includes(tx.category) ? categories : [tx.category, ...categories];

  function start() {
    setCategory(tx.category); setNote(tx.description ?? ""); setExcluded(tx.excludedFromAnalytics); setError(""); setOpen(true);
  }
  async function save() {
    setBusy(true); setError("");
    try {
      await edit(`/api/edits/transactions/${tx.id}`, "PATCH", { category, description: note, excludedFromAnalytics: excluded });
      setOpen(false);
      router.refresh();
    } catch (e) { setError(errorText(e)); }
    setBusy(false);
  }
  async function trash() {
    setBusy(true); setError("");
    try {
      await edit(`/api/edits/transactions/${tx.id}/trash`, "POST");
      router.push("/transactions/trash");
      router.refresh();
    } catch (e) { setError(errorText(e)); setBusy(false); }
  }

  return (
    <>
      <button type="button" className={pill} onClick={start}><Icon name="pencil" className="size-4" />Edit</button>
      <button type="button" className={`${pill} text-error`} onClick={() => { setError(""); setTrashing(true); }}><Icon name="trash" className="size-4" />Move to trash</button>

      <Sheet open={open} title="Edit transaction" onClose={() => { if (!busy) setOpen(false); }}>
        <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); void save(); }}>
          <Labelled label="Category">
            <select className={inputClass} value={category} onChange={(e) => setCategory(e.target.value)}>
              {options.map((c) => <option key={c} value={c}>{c}</option>)}
            </select>
          </Labelled>
          <Labelled label="Note" hint="Shown as the description on your phone too.">
            <textarea className={`${inputClass} min-h-24 py-3`} value={note} maxLength={2000} onChange={(e) => setNote(e.target.value)} />
          </Labelled>
          <Switch label="Exclude from analytics" hint="It stays listed but isn't counted in totals." checked={excluded} onChange={setExcluded} />
          <p role="alert" className="text-sm text-error empty:hidden">{error}</p>
          <div className="flex flex-wrap justify-end gap-3 pt-2">
            <Button type="button" tone="plain" disabled={busy} onClick={() => setOpen(false)}>Cancel</Button>
            <Button type="submit" disabled={busy}>{busy ? "Saving…" : "Save"}</Button>
          </div>
        </form>
      </Sheet>

      <ConfirmDialog open={trashing} title="Move to trash?" confirm="Move to trash" busy={busy} busyLabel="Moving…" error={error}
        onConfirm={() => void trash()} onClose={() => { if (!busy) setTrashing(false); }}>
        <p>It leaves your totals here and on your phone at its next sync. You can restore it from Trash.</p>
      </ConfirmDialog>
    </>
  );
}

/** Restore, on a row in Trash. */
export function RestoreButton({ id, label }: { id: number; label: string }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function restore() {
    setBusy(true); setError("");
    try { await edit(`/api/edits/transactions/${id}/restore`, "POST"); router.refresh(); } catch (e) { setError(errorText(e)); }
    setBusy(false);
  }
  return (
    <span className="flex shrink-0 flex-col items-end gap-1">
      <Button type="button" tone="plain" className="inline-flex min-h-11 min-w-11 items-center justify-center gap-1.5 px-3 text-sm sm:px-4" disabled={busy}
        aria-label={`Restore ${label}`} onClick={() => void restore()}>
        <Icon name="undo" className="size-4" /><span className="max-sm:sr-only">{busy ? "Restoring…" : "Restore"}</span>
      </Button>
      <span role="alert" className="max-w-48 text-right text-xs text-error empty:hidden">{error}</span>
    </span>
  );
}
