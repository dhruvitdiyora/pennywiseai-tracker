"use client";

import { useState } from "react";
import { Button, Card, Field } from "./ui";

export function AuthForm({ mode }: { mode: "sign-in" | "setup" }) {
  const setup = mode === "setup";
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(form: FormData) {
    setBusy(true);
    setError("");
    const get = (k: string) => String(form.get(k) ?? "");
    try {
      const res = await fetch(setup ? "/api/auth/sign-up/email" : "/api/auth/sign-in/email", {
        method: "POST",
        headers: { "Content-Type": "application/json", ...(setup && { "x-setup-token": get("token") }) },
        body: JSON.stringify({ email: get("email"), password: get("password"), ...(setup && { name: "Owner" }) }),
      });
      // A full load, so nothing from before sign-in stays in the client cache.
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination
      if (res.ok) return window.location.assign("/");
      setError(
        res.status === 429 ? "Too many tries. Wait a minute, then try again."
        : res.status >= 500 ? "The server had a problem. Try again."
        : setup ? "Couldn't create the account. Check the setup token and use a password of at least 12 characters."
        : "Wrong email or password.",
      );
    } catch {
      setError("Couldn't reach the server.");
    }
    setBusy(false);
  }

  return (
    <main className="relative isolate flex min-h-dvh flex-col items-center justify-center p-4">
      <div aria-hidden="true" className="backdrop pointer-events-none absolute inset-0 -z-10" />
      <div className="w-full max-w-sm">
      <div className="mb-6 flex flex-col items-center gap-3 text-center">
        <span className="grid size-14 place-items-center rounded-2xl bg-primary text-2xl font-black text-on-primary" aria-hidden="true">₹</span>
        <h1 className="text-3xl font-bold tracking-tight">{setup ? "Set up PennyWise" : "PennyWise"}</h1>
        <p className="text-sm text-muted">{setup ? "Create the one account that can open this site." : "Sign in to see your money."}</p>
      </div>
      <Card>
        <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); void submit(new FormData(e.currentTarget)); }}>
          {setup && <Field label="Setup token" name="token" type="password" autoComplete="off" required hint="SETUP_TOKEN from the server's .env file" />}
          <Field label="Email" name="email" type="email" autoComplete="username" required />
          <Field label="Password" name="password" type="password" required minLength={setup ? 12 : undefined}
            autoComplete={setup ? "new-password" : "current-password"} hint={setup ? "At least 12 characters" : undefined} />
          <p role="alert" className="text-sm text-error empty:hidden">{error}</p>
          <Button className="w-full" disabled={busy}>{busy ? "One moment…" : setup ? "Create account" : "Sign in"}</Button>
        </form>
      </Card>
      </div>
    </main>
  );
}
