"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, useSyncExternalStore } from "react";
import type { EntryText } from "./activity-text";
import { ConfirmDialog } from "./ConfirmDialog";
import { Icon } from "./icons";
import { edit, errorText } from "./Sheet";
import { Button } from "./ui";

/** One entry, worked out on the server (amounts already masked when hidden). */
export interface ActivityRow {
  id: number;
  at: string;
  text: EntryText;
  undo: "available" | "undone" | "none";
  /** Why there is no Undo, when there isn't. */
  reason?: string;
  /** The transaction's page (or Trash), when it is still there. */
  href: string | null;
  undoMessage: string;
  redoMessage: string;
  /** This entry undid another (its Redo is on that one). */
  isUndo: boolean;
}

const never = () => () => {};
const DOT: Record<EntryText["dot"], string> = { add: "bg-income", change: "bg-loan", delete: "bg-expense", bulk: "bg-outline" };
const KIND: Record<EntryText["dot"], string> = { add: "Added", change: "Changed", delete: "Deleted", bulk: "Summary" };

/** The day an instant falls on, on this clock ("2026-12-15"); UTC until the page runs. */
function dayKey(iso: string, utc: boolean) {
  const d = new Date(iso);
  return utc ? iso.slice(0, 10) : `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}
function dayTitle(key: string, today: string, yesterday: string) {
  if (key === today) return "Today";
  if (key === yesterday) return "Yesterday";
  return new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", month: "short", year: "numeric", timeZone: "UTC" }).format(new Date(`${key}T00:00:00Z`));
}
const timeOf = (iso: string, utc: boolean) => new Intl.DateTimeFormat("en-GB", { hour: "2-digit", minute: "2-digit", ...(utc ? { timeZone: "UTC" } : {}) }).format(new Date(iso));

/**
 * The activity list: entries under day headings (on the viewer's clock), each with a coloured dot
 * for its kind, what changed, the merchant and amount, when and on which device, and Undo or Redo
 * behind a dialog that says what will happen.
 */
export function ActivityList({ rows, label = "Activity" }: { rows: ActivityRow[]; label?: string }) {
  const inBrowser = useSyncExternalStore(never, () => true, () => false);
  const utc = !inBrowser;
  const now = new Date();
  const today = dayKey(now.toISOString(), utc);
  const yesterday = dayKey(new Date(now.getTime() - 86_400_000).toISOString(), utc);
  const days: { key: string; rows: ActivityRow[] }[] = [];
  for (const r of rows) {
    const key = dayKey(r.at, utc);
    const last = days[days.length - 1];
    if (last?.key === key) last.rows.push(r); else days.push({ key, rows: [r] });
  }
  return (
    <div className="space-y-4">
      {days.map((d) => (
        <section key={d.key} aria-label={dayTitle(d.key, today, yesterday)}>
          <h2 className="px-4 pb-2 text-sm font-semibold text-muted">{dayTitle(d.key, today, yesterday)}</h2>
          <ul aria-label={`${label}, ${dayTitle(d.key, today, yesterday)}`} className="rows">
            {d.rows.map((r) => <Entry key={r.id} row={r} utc={utc} />)}
          </ul>
        </section>
      ))}
    </div>
  );
}

function Entry({ row, utc }: { row: ActivityRow; utc: boolean }) {
  const router = useRouter();
  const [open, setOpen] = useState<"undo" | "redo" | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const t = row.text;
  async function act(kind: "undo" | "redo") {
    setBusy(true); setError("");
    try {
      await edit(`/api/edits/activity/${row.id}/${kind}`, "POST");
      setOpen(null);
      router.refresh();
    } catch (e) { setError(errorText(e)); }
    setBusy(false);
  }
  const undone = row.undo === "undone";
  return (
    <li className="flex items-start gap-3 px-4 py-3">
      <span aria-hidden="true" className={`mt-1.5 size-2.5 shrink-0 rounded-full ${DOT[t.dot]}`} />
      <span className="min-w-0 flex-1">
        <span className="sr-only">{KIND[t.dot]}: </span>
        <span className={`block font-medium [overflow-wrap:anywhere] ${undone ? "text-muted line-through decoration-1" : ""}`}>{t.title}</span>
        {(t.subject || t.amount) && (
          <span className="mt-0.5 flex min-w-0 items-baseline justify-between gap-2 text-sm">
            {row.href ? <Link href={row.href} className="min-w-0 truncate font-medium text-text underline-offset-2 hover:underline">{t.subject}</Link>
              : <span className="min-w-0 truncate">{t.subject}</span>}
            {t.amount && <span className="shrink-0 font-semibold whitespace-nowrap tabular-nums">{t.amount}</span>}
          </span>
        )}
        {t.note && <span className="mt-0.5 block text-xs text-muted">{t.note}</span>}
        <span className="mt-1 flex flex-wrap items-center gap-x-2 text-xs text-muted">
          <time dateTime={row.at}>{timeOf(row.at, utc)}{utc ? " UTC" : ""}</time>
          <span aria-hidden="true">·</span>
          <span className="inline-flex items-center gap-1"><Icon name={t.by === "Website" ? "code" : t.by === "Import" ? "upload" : "phone"} className="size-3.5" />{t.by}</span>
          {undone && <><span aria-hidden="true">·</span><span className="font-semibold text-text">Undone</span></>}
        </span>
        {row.undo === "none" && row.reason && t.dot !== "bulk" && !row.isUndo && <span className="mt-1 block truncate text-xs text-muted" title={row.reason}>{row.reason}</span>}
      </span>
      {row.undo !== "none" && (
        <Button type="button" tone="plain" className="min-w-11 shrink-0 gap-1.5 px-3.5" disabled={busy}
          aria-label={`${undone ? "Redo" : "Undo"}: ${t.title}${t.subject ? `, ${t.subject}` : ""}`} onClick={() => { setError(""); setOpen(undone ? "redo" : "undo"); }}>
          <Icon name={undone ? "redoArrow" : "undoArrow"} className="size-5" /><span>{undone ? "Redo" : "Undo"}</span>
        </Button>
      )}
      <ConfirmDialog open={open !== null} title={open === "redo" ? "Redo this change?" : "Undo this change?"} confirm={open === "redo" ? "Redo" : "Undo"}
        busy={busy} busyLabel={open === "redo" ? "Redoing…" : "Undoing…"} error={error}
        onConfirm={() => void act(open ?? "undo")} onClose={() => { if (!busy) setOpen(null); }}>
        <p className="font-medium text-text">{t.title}{t.subject ? ` · ${t.subject}` : ""}</p>
        <p>{open === "redo" ? row.redoMessage : row.undoMessage}</p>
      </ConfirmDialog>
    </li>
  );
}
