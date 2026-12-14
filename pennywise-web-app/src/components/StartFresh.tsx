"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { CURRENCIES } from "@/core/format";
import { Labelled, edit, errorText } from "./Sheet";
import { Button, Card, IconTile, buttonClass } from "./ui";

/** An account with nothing in it yet: begin here with a currency, or bring data from the phone app. */
export function StartFresh() {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function start(currency: string) {
    setBusy(true); setError("");
    try {
      await edit("/api/edits/start", "POST", { currency, timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone });
      router.push("/");
      router.refresh();
    } catch (e) { setError(errorText(e)); setBusy(false); }
  }

  return (
    <div className="grid max-w-4xl grid-cols-1 items-start gap-4 lg:grid-cols-2">
      <Card>
        <div className="mb-3 flex items-center gap-4"><IconTile icon="plus" hue="green" /><h2 className="min-w-0 text-lg font-semibold">Start from zero</h2></div>
        <p className="mb-4 text-sm text-muted">Pick the currency you use most, then add your expenses here. You don&rsquo;t need a phone app or a backup.</p>
        <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); void start(String(new FormData(e.currentTarget).get("currency"))); }}>
          <Labelled label="Your currency">
            <select name="currency" defaultValue="INR">
              {CURRENCIES.map((c) => <option key={c} value={c}>{c}</option>)}
            </select>
          </Labelled>
          <p role="alert" className="text-sm text-error empty:hidden">{error}</p>
          <Button type="submit" disabled={busy} className="w-full sm:w-auto">{busy ? "Starting…" : "Start"}</Button>
        </form>
      </Card>
      <Card>
        <div className="mb-3 flex items-center gap-4"><IconTile icon="sync" hue="teal" /><h2 className="min-w-0 text-lg font-semibold">Already use the Android app?</h2></div>
        <p className="mb-4 text-sm text-muted">In the app, open Settings → Backup &amp; import → Sync with web app and sign in with this same account. Your data arrives here by itself. Or load a backup file you saved from it.</p>
        <Link href="/import" className={buttonClass("plain")}>Import a backup</Link>
      </Card>
    </div>
  );
}
