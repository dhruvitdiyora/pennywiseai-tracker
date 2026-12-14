"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { PRESET_COLORS } from "@/core/category-colors";
import type { Avatar as AvatarData } from "@/core/icons";
import { Avatar } from "./Avatar";
import { Icon } from "./icons";
import { choiceChip } from "./Chips";
import { Labelled, Sheet, edit, errorText } from "./Sheet";
import { Button, Pill, SectionHead } from "./ui";

export interface CategoryItem { id: number; name: string; color: string; isIncome: boolean; isSystem: boolean; pending: boolean; avatar: AvatarData }

interface Draft { id: number | null; name: string; color: string; isIncome: boolean; isSystem: boolean; was: string }

function Group({ title, items, onEdit }: { title: string; items: CategoryItem[]; onEdit: (c: CategoryItem) => void }) {
  if (!items.length) return null;
  return (
    <section>
      <SectionHead title={title}><span className="text-sm text-muted">{items.length}</span></SectionHead>
      <ul className="rows">
        {items.map((c) => (
          <li key={c.id}>
            <button type="button" onClick={() => onEdit(c)}
              className="tap flex min-h-18 w-full items-center gap-3 p-3 text-left -outline-offset-2">
              <Avatar avatar={c.avatar} />
              <span className="min-w-0 flex-1">
                <span className="block font-medium break-words">{c.name}</span>
                <span className="flex flex-wrap gap-1.5 pt-0.5">
                  <span className="inline-flex items-center gap-1.5 text-xs text-muted"><span className="size-2.5 rounded-full" style={{ background: c.color }} />{c.color.toUpperCase()}</span>
                  {c.isSystem && <Pill>Built in</Pill>}
                  {c.pending && <Pill>Waiting for your phone</Pill>}
                </span>
              </span>
              <Icon name="chevronRight" className="text-muted" />
            </button>
          </li>
        ))}
      </ul>
    </section>
  );
}

/** Categories: add one, or change a name, colour or kind. A new name moves everything that used the old one. */
export function Categories({ items }: { items: CategoryItem[] }) {
  const router = useRouter();
  const [draft, setDraft] = useState<Draft | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [done, setDone] = useState("");

  const open = (d: Draft) => { setError(""); setDone(""); setDraft(d); };
  async function save() {
    if (!draft) return;
    setBusy(true); setError("");
    try {
      const body = { name: draft.name, color: draft.color, isIncome: draft.isIncome };
      if (draft.id === null) {
        await edit("/api/edits/categories", "POST", body);
        setDone(`Added ${draft.name.trim()}.`);
      } else {
        const r = await edit<{ changed: boolean; moved: number }>(`/api/edits/categories/${draft.id}`, "PATCH", body);
        setDone(r.moved > 0 ? `Saved. ${r.moved} ${r.moved === 1 ? "row now uses" : "rows now use"} the new name.` : "Saved.");
      }
      setDraft(null);
      router.refresh();
    } catch (e) { setError(errorText(e)); }
    setBusy(false);
  }

  const colors = draft && !PRESET_COLORS.includes(draft.color.toUpperCase()) ? [...PRESET_COLORS, draft.color.toUpperCase()] : PRESET_COLORS;
  return (
    <>
      <div className="mb-2 flex flex-wrap items-center gap-3">
        <Button type="button" onClick={() => open({ id: null, name: "", color: PRESET_COLORS[9]!, isIncome: false, isSystem: false, was: "" })}>
          <Icon name="plus" />Add category
        </Button>
        <p role="status" className="text-sm text-muted empty:hidden">{done}</p>
      </div>
      <div className="grid grid-cols-1 items-start gap-x-6 gap-y-3 xl:grid-cols-2">
        <Group title="Expense" items={items.filter((c) => !c.isIncome)} onEdit={(c) => open({ ...c, was: c.name })} />
        <Group title="Income" items={items.filter((c) => c.isIncome)} onEdit={(c) => open({ ...c, was: c.name })} />
      </div>

      <Sheet open={draft !== null} title={draft?.id === null ? "New category" : `Edit ${draft?.was ?? ""}`} onClose={() => { if (!busy) setDraft(null); }}>
        {draft && (
          <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); void save(); }}>
            <Labelled label="Name" hint={draft.id !== null && draft.name.trim() !== draft.was ? `Transactions, splits, budgets, rules and mappings using ${draft.was} move to the new name.` : undefined}>
              <input required maxLength={60} value={draft.name} onChange={(e) => setDraft({ ...draft, name: e.target.value })} />
            </Labelled>
            <fieldset>
              <legend className="px-1 text-sm text-muted">Colour</legend>
              <div className="mt-2 grid grid-cols-[repeat(auto-fill,minmax(2.75rem,1fr))] gap-2 rounded-[20px] bg-card p-3">
                {colors.map((c) => (
                  <label key={c} className="grid aspect-square cursor-pointer place-items-center rounded-full ring-offset-2 ring-offset-card has-checked:ring-2 has-checked:ring-text has-focus-visible:outline-2 has-focus-visible:outline-primary"
                    style={{ background: c }}>
                    <input type="radio" name="color" value={c} className="sr-only" aria-label={c} checked={draft.color.toUpperCase() === c} onChange={() => setDraft({ ...draft, color: c })} />
                  </label>
                ))}
              </div>
            </fieldset>
            <fieldset disabled={draft.isSystem}>
              <legend className="px-1 text-sm text-muted">Kind{draft.isSystem ? " (fixed for a built-in category)" : ""}</legend>
              <div className="mt-2 flex gap-2">
                {([[false, "Expense"], [true, "Income"]] as const).map(([v, label]) => (
                  <label key={label} className={`${choiceChip} min-h-11`}>
                    <input type="radio" name="kind" className="sr-only" checked={draft.isIncome === v} onChange={() => setDraft({ ...draft, isIncome: v })} />
                    {label}
                  </label>
                ))}
              </div>
            </fieldset>
            <p role="alert" className="text-sm text-error empty:hidden">{error}</p>
            <div className="flex flex-wrap justify-end gap-2 pt-2">
              <Button type="button" tone="plain" disabled={busy} onClick={() => setDraft(null)}>Cancel</Button>
              <Button type="submit" disabled={busy}>{busy ? "Saving…" : draft.id === null ? "Add" : "Save"}</Button>
            </div>
          </form>
        )}
      </Sheet>
    </>
  );
}
