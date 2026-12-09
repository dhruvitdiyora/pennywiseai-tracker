"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { edit, errorText } from "./Sheet";
import { Button } from "./ui";

/** "Use this version" and "Dismiss" on one logged conflict. */
export function ConflictActions({ id }: { id: number }) {
  const router = useRouter();
  const [busy, setBusy] = useState<"use" | "dismiss" | null>(null);
  const [error, setError] = useState("");
  async function act(kind: "use" | "dismiss") {
    setBusy(kind); setError("");
    try {
      await edit(`/api/edits/conflicts/${id}`, kind === "use" ? "POST" : "DELETE");
      router.refresh();
    } catch (e) { setError(errorText(e)); setBusy(null); }
  }
  return (
    <div className="mt-4 flex flex-wrap items-center justify-end gap-3">
      <p role="alert" className="mr-auto text-sm text-error empty:hidden">{error}</p>
      <Button type="button" tone="plain" disabled={busy !== null} onClick={() => void act("dismiss")}>{busy === "dismiss" ? "Dismissing…" : "Dismiss"}</Button>
      <Button type="button" disabled={busy !== null} onClick={() => void act("use")}>{busy === "use" ? "Using…" : "Use this version"}</Button>
    </div>
  );
}
