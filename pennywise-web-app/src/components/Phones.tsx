"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useMemo, useState } from "react";
import { encode } from "uqr";
import { ConfirmDialog } from "./ConfirmDialog";
import { LocalTime } from "./LocalTime";
import { Button, Card, IconTile, RowBody, SectionHead, rowClass } from "./ui";

/** [paired] and [lastSeen] are ISO times. */
export interface PhoneRow { id: string; name: string; paired: string; lastSeen: string | null; method: string }

/** How a phone got its token, as the list says it. */
const HOW: Record<string, string> = { code: "Paired with a code", password: "Signed in with email and password", google: "Signed in with Google" };
interface Code { code: string; expiresAt: string; url: string }

const message = (e: unknown) => (e instanceof Error && e.message !== "Failed to fetch" ? e.message : "Couldn't reach the server. Try again.");
async function call(url: string, method: string) {
  const res = await fetch(url, { method, headers: { "x-pennywise": "1" } });
  const data = (await res.json().catch(() => ({}))) as { error?: string } & Partial<Code>;
  if (!res.ok) throw new Error(data.error ?? "That didn't work. Try again.");
  return data;
}

/** The pairing QR: dark squares on white, whatever the theme, so every camera can read it. */
function Qr({ text }: { text: string }) {
  const { data, size } = useMemo(() => encode(text, { ecc: "M", border: 2 }), [text]);
  const path = data.flatMap((row, y) => row.map((on, x) => (on ? `M${x} ${y}h1v1h-1z` : ""))).join("");
  return (
    <svg viewBox={`0 0 ${size} ${size}`} role="img" aria-label="QR code for pairing" shapeRendering="crispEdges"
      className="size-44 shrink-0 rounded-2xl bg-white p-1">
      <path d={path} fill="#000" />
    </svg>
  );
}

/** "AB3D-EF7H": easier to read out and type. */
const spaced = (code: string) => `${code.slice(0, 4)}-${code.slice(4)}`;

/** Whole minutes until [until], counted from [from] and then every 15 seconds. */
function useMinutesLeft(until: string | null, from: number) {
  const [tick, setTick] = useState(from);
  useEffect(() => {
    if (!until) return;
    const t = setInterval(() => setTick(Date.now()), 15_000);
    return () => clearInterval(t);
  }, [until]);
  const now = Math.max(tick, from);
  return until ? Math.max(0, Math.ceil((Date.parse(until) - now) / 60_000)) : 0;
}

/** Settings → Phones: pair a phone with a short code or QR, and unpair one. */
export function Phones({ phones, conflicts = 0 }: { phones: PhoneRow[]; conflicts?: number }) {
  const router = useRouter();
  const [code, setCode] = useState<Code | null>(null);
  const [madeAt, setMadeAt] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [target, setTarget] = useState<PhoneRow | null>(null);
  const [dialogError, setDialogError] = useState("");
  const left = useMinutesLeft(code?.expiresAt ?? null, madeAt);
  const expired = code !== null && left === 0;

  async function makeCode() {
    setBusy(true); setError("");
    try { const made = (await call("/api/sync/codes", "POST")) as Code; setMadeAt(Date.now()); setCode(made); } catch (e) { setError(message(e)); }
    setBusy(false);
  }
  async function unpair() {
    if (!target) return;
    setBusy(true); setDialogError("");
    try {
      await call(`/api/sync/devices/${encodeURIComponent(target.id)}`, "DELETE");
      setTarget(null);
      router.refresh();
    } catch (e) { setDialogError(message(e)); }
    setBusy(false);
  }

  return (
    <div className="max-w-2xl space-y-4">
      <Card>
      <div className="mb-3 flex items-center gap-4"><IconTile icon="sync" hue="teal" /><h2 className="text-lg font-semibold">Sync with the Android app</h2></div>
      <p className="mb-4 text-sm text-muted">
        A paired phone sends its changes here and gets the ones made elsewhere. In Kharcha Paani on the phone, sign in to this site (email and password, or Google) or use a code from here. While a phone is paired, backup files can&rsquo;t be imported.
      </p>
      {code && !expired ? (
        <div className="mb-4 flex flex-col gap-4 rounded-[20px] bg-high p-4 sm:flex-row sm:items-center">
          <Qr text={JSON.stringify({ url: code.url, code: code.code })} />
          <div className="min-w-0 flex-1">
            <p className="text-sm text-muted">In Kharcha Paani on your phone, open Settings → Sync and scan this, or type:</p>
            <p className="mt-2 font-mono text-3xl font-semibold tracking-[0.15em]" aria-label={`Code ${code.code.split("").join(" ")}`}>{spaced(code.code)}</p>
            <p className="mt-2 text-sm text-muted">Site: <span className="break-all text-text">{code.url}</span></p>
            <p className="mt-1 text-xs text-muted">Works once, for {left} more {left === 1 ? "minute" : "minutes"}.</p>
          </div>
        </div>
      ) : (
        <div className="flex flex-wrap items-center gap-3">
          <Button type="button" disabled={busy} onClick={() => void makeCode()}>{busy ? "Working…" : "Pair a phone"}</Button>
          {expired && <span className="text-sm text-muted">That code has expired. Make a new one.</span>}
        </div>
      )}
      <p role="alert" className="mt-3 text-sm text-error empty:hidden">{error}</p>
      </Card>
      {conflicts > 0 && (
        <div className="rows"><Link href="/settings/conflicts" className={rowClass}><RowBody icon="alert" hue="amber" title={`${conflicts} ${conflicts === 1 ? "conflict" : "conflicts"}`} sub="Versions that lost to a newer change" /></Link></div>
      )}
      <section>
      <SectionHead title="Paired phones" />
      {phones.length === 0 ? (
        <Card className="text-sm text-muted">No phone is paired.</Card>
      ) : (
        <ul className="rows">
          {phones.map((p) => (
            <li key={p.id} className="flex min-h-18 items-center gap-3 p-3">
              <IconTile icon="phone" />
              <span className="min-w-0 flex-1">
                <span className="block font-medium break-words">{p.name}</span>
                <span className="block text-sm text-muted">{HOW[p.method] ?? HOW.code} <LocalTime at={p.paired} dayOnly /> · {p.lastSeen ? <>last seen <LocalTime at={p.lastSeen} /></> : "not synced yet"}</span>
              </span>
              <Button type="button" tone="danger" className="px-4" onClick={() => { setDialogError(""); setTarget(p); }}>Unpair</Button>
            </li>
          ))}
        </ul>
      )}
      </section>
      <ConfirmDialog open={target !== null} title={`Unpair ${target?.name ?? "this phone"}?`} confirm="Unpair" busy={busy} busyLabel="Unpairing…" error={dialogError}
        onConfirm={() => void unpair()} onClose={() => { if (!busy) setTarget(null); }}>
        <p>It stops syncing at once. Its data stays on the phone, and what it sent stays on this site.</p>
        <p>To sync it again, pair it again.</p>
      </ConfirmDialog>
    </div>
  );
}
