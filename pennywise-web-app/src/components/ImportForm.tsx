"use client";

import { useRouter } from "next/navigation";
import { useRef, useState } from "react";
import { Button, Card, IconTile } from "./ui";

export function ImportForm({ hasData }: { hasData: boolean }) {
  const router = useRouter();
  const input = useRef<HTMLInputElement>(null);
  const [busy, setBusy] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [message, setMessage] = useState<{ text: string; bad: boolean } | null>(null);

  async function send(method: "POST" | "DELETE", done: string, body?: File) {
    setBusy(true);
    setMessage(null);
    try {
      const res = await fetch("/api/import", { method, body, headers: { "x-pennywise": "1", "Content-Type": "application/json" } });
      const data = (await res.json().catch(() => ({}))) as { error?: string };
      setMessage(res.ok ? { text: done, bad: false } : { text: data.error ?? "That didn't work. Try again.", bad: true });
      if (res.ok) router.refresh();
    } catch {
      setMessage({ text: "Couldn't reach the server. Try again.", bad: true });
    }
    if (input.current) input.current.value = "";
    setConfirming(false);
    setBusy(false);
  }

  return (
    <Card className="space-y-4">
      <div className="flex items-center gap-4"><IconTile icon="upload" hue="green" /><h2 className="min-w-0 text-lg font-semibold">Load a backup from your phone</h2></div>
      <p className="text-sm text-muted">
        On your phone, export a full backup from Settings, then choose that file here. It replaces what&rsquo;s on this site.
        Notifications, chats and receipts in the file are not saved. SMS text is stored on the server, so a phone you pair
        later matches these rows, but no page shows it.
      </p>
      <input ref={input} type="file" accept=".pennywisebackup,.json,application/json" aria-label="Backup file" className="sr-only" tabIndex={-1}
        onChange={(e) => { const f = e.target.files?.[0]; if (f) void send("POST", "Backup imported.", f); }} />
      <div className="flex flex-wrap gap-2">
        <Button disabled={busy} onClick={() => input.current?.click()}>{busy ? "Working…" : "Choose backup file"}</Button>
        {hasData && !confirming && <Button tone="danger" disabled={busy} onClick={() => setConfirming(true)}>Delete all data</Button>}
        {confirming && (
          <>
            <Button tone="danger" disabled={busy} onClick={() => void send("DELETE", "All data deleted from this site.")}>Yes, delete it from this site</Button>
            <Button tone="plain" disabled={busy} onClick={() => setConfirming(false)}>Keep it</Button>
          </>
        )}
      </div>
      <p role="status" className={`text-sm empty:hidden ${message?.bad ? "text-error" : ""}`}>{message?.text}</p>
    </Card>
  );
}
