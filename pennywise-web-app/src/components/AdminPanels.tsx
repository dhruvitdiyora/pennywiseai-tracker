"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmDialog } from "./ConfirmDialog";
import type { Avatar as AvatarData } from "@/core/icons";
import { Avatar } from "./Avatar";
import { Labelled } from "./Sheet";
import { Button, Card, Field, IconTile, Pill, SectionHead } from "./ui";

export interface InviteRow { id: string; note: string | null; created: string; expires: string; status: "active" | "used" | "revoked" | "expired"; usedBy: string | null }
export interface UserRow { id: string; name: string; email: string; role: "admin" | "member"; joined: string; lastImport: string | null; transactions: number; rows: number; you: boolean; avatar: AvatarData }

const call = async (url: string, method: string, body?: object) => {
  const res = await fetch(url, { method, headers: { "Content-Type": "application/json", "x-pennywise": "1" }, body: body && JSON.stringify(body) });
  const data = (await res.json().catch(() => ({}))) as { error?: string; link?: string };
  if (!res.ok) throw new Error(data.error ?? "That didn't work. Try again.");
  return data;
};
const message = (e: unknown) => (e instanceof Error && e.message !== "Failed to fetch" ? e.message : "Couldn't reach the server. Try again.");

const STATUS: Record<InviteRow["status"], string> = { active: "Active", used: "Used", revoked: "Revoked", expired: "Expired" };

/** Make an invite link (shown once, to copy), and the list of earlier ones with Revoke. */
export function Invites({ invites }: { invites: InviteRow[] }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [link, setLink] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const [error, setError] = useState("");

  async function make(form: FormData) {
    setBusy(true); setError(""); setCopied(false);
    try {
      const data = await call("/api/admin/invites", "POST", { note: String(form.get("note") ?? ""), days: Number(form.get("days") ?? 7) });
      setLink(data.link ?? null);
      router.refresh();
    } catch (e) { setError(message(e)); }
    setBusy(false);
  }
  async function revoke(id: string) {
    setBusy(true); setError("");
    try { await call(`/api/admin/invites/${encodeURIComponent(id)}`, "DELETE"); router.refresh(); } catch (e) { setError(message(e)); }
    setBusy(false);
  }
  async function copy() {
    if (!link) return;
    try { await navigator.clipboard.writeText(link); setCopied(true); } catch { setError("Couldn't copy. Select the link and copy it yourself."); }
  }

  return (
    <div className="space-y-4">
    <Card>
      <div className="mb-3 flex items-center gap-4"><IconTile icon="personAdd" hue="green" /><h2 className="text-lg font-semibold">Invite someone</h2></div>
      <p className="mb-4 text-sm text-muted">Each link makes one account, by email and password or with Google. Send it privately: anyone holding it can sign up.</p>
      <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); void make(new FormData(e.currentTarget)); }}>
        <Field label="Note (optional)" name="note" maxLength={100} placeholder="Who it's for" />
        <Labelled label="Works for">
          <select name="days" defaultValue="7"><option value="1">1 day</option><option value="7">7 days</option><option value="30">30 days</option></select>
        </Labelled>
        <div>
          <Button disabled={busy}>{busy ? "Working…" : "Make invite link"}</Button>
        </div>
      </form>
      {link && (
        <div className="mt-4 rounded-[20px] bg-high p-4">
          <p className="text-sm font-medium">New invite link. It&rsquo;s shown only now.</p>
          <div className="mt-2 flex flex-col gap-2 sm:flex-row sm:items-center">
            <input readOnly value={link} aria-label="Invite link" onFocus={(e) => e.currentTarget.select()}
              className="min-h-11 min-w-0 flex-1 rounded-2xl bg-card px-4 font-mono text-xs text-text sm:text-sm" />
            <Button type="button" tone="plain" onClick={() => void copy()}>{copied ? "Copied" : "Copy link"}</Button>
          </div>
        </div>
      )}
      <p role="alert" className="mt-3 text-sm text-error empty:hidden">{error}</p>
    </Card>
      {invites.length > 0 && (
        <section>
        <SectionHead title="Invites" />
        <ul className="rows">
          {invites.map((i) => (
            <li key={i.id} className="flex min-h-18 flex-wrap items-center gap-x-3 gap-y-1 px-4 py-3">
              <span className="min-w-0 flex-1">
                <span className="block font-medium break-words">{i.note || "Invite"}</span>
                <span className="block text-xs text-muted">
                  Made {i.created} · {i.status === "used" ? `used by ${i.usedBy ?? "a deleted user"}` : i.status === "active" ? `works until ${i.expires}` : i.status === "expired" ? `expired ${i.expires}` : "revoked"}
                </span>
              </span>
              <Pill>{STATUS[i.status]}</Pill>
              {i.status === "active" && <Button type="button" tone="danger" className="px-4" disabled={busy} onClick={() => void revoke(i.id)}>Revoke</Button>}
            </li>
          ))}
        </ul>
        </section>
      )}
    </div>
  );
}

/** Everyone with an account; delete (with a confirm) for anyone but yourself. */
export function Users({ users }: { users: UserRow[] }) {
  const router = useRouter();
  const [target, setTarget] = useState<UserRow | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function remove() {
    if (!target) return;
    setBusy(true); setError("");
    try {
      await call(`/api/admin/users/${encodeURIComponent(target.id)}`, "DELETE");
      setTarget(null);
      router.refresh();
    } catch (e) { setError(message(e)); }
    setBusy(false);
  }

  return (
    <section>
      <SectionHead title="Users"><span className="text-sm text-muted">{users.length}</span></SectionHead>
      <ul className="rows">
        {users.map((u) => (
          <li key={u.id} className="flex flex-wrap items-center gap-x-3 gap-y-2 p-3">
            <Avatar avatar={u.avatar} />
            <span className="min-w-0 flex-1 basis-44">
              <span className="flex flex-wrap items-center gap-2">
                <span className="truncate font-medium">{u.name || u.email}</span>
                {u.role === "admin" && <Pill>Admin</Pill>}
                {u.you && <Pill>You</Pill>}
              </span>
              <span className="block truncate text-sm text-muted">{u.email}</span>
              <span className="block text-xs text-muted">
                Joined {u.joined} · {u.lastImport ? `last import ${u.lastImport}` : "nothing imported"} · {u.transactions.toLocaleString("en-GB")} transactions, {u.rows.toLocaleString("en-GB")} rows
              </span>
            </span>
            {!u.you && <Button type="button" tone="danger" className="px-4" onClick={() => { setError(""); setTarget(u); }}>Delete</Button>}
          </li>
        ))}
      </ul>
      <ConfirmDialog open={target !== null} title={`Delete ${target?.name || target?.email || "this user"}?`} confirm="Delete user and data" busy={busy} error={error}
        onConfirm={() => void remove()} onClose={() => { if (!busy) setTarget(null); }}>
        <p>Their account, sign-in methods and everything they imported are removed from this site for good. Their phone isn&rsquo;t touched.</p>
      </ConfirmDialog>
    </section>
  );
}
