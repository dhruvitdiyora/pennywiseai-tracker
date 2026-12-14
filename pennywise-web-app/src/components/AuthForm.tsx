"use client";

import { useState } from "react";
import { Button, Card, Field } from "./ui";
import { AppMark } from "./AppMark";

type Mode = "sign-in" | "setup" | "invite";

const HEAD: Record<Mode, [string, string]> = {
  "sign-in": ["Kharcha Paani", "Sign in to see your money."],
  setup: ["Set up Kharcha Paani", "Create the first account. It runs this site and can invite others."],
  invite: ["You’ve been invited", "Create your account on this Kharcha Paani site. Only you will see your data."],
};

/** Google's own "G", in its colours (its sign-in button guidelines). */
function GoogleMark() {
  return (
    <svg viewBox="0 0 48 48" className="size-5 shrink-0" aria-hidden="true" focusable="false">
      <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z" />
      <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z" />
      <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z" />
      <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z" />
    </svg>
  );
}

/**
 * Sign in, first-run setup (with SETUP_TOKEN) or sign-up from an invite link. Google is
 * offered when the server has it set up; from an invite, the link's token goes with it.
 */
export function AuthForm({ mode, google = false, inviteToken, notice }: { mode: Mode; google?: boolean; inviteToken?: string; notice?: string }) {
  const signUp = mode !== "sign-in";
  const [error, setError] = useState(notice ?? "");
  const [busy, setBusy] = useState(false);
  const [title, sub] = HEAD[mode];

  async function submit(form: FormData) {
    setBusy(true);
    setError("");
    const get = (k: string) => String(form.get(k) ?? "");
    try {
      const res = await fetch(signUp ? "/api/auth/sign-up/email" : "/api/auth/sign-in/email", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          ...(mode === "setup" && { "x-setup-token": get("token") }),
          ...(mode === "invite" && inviteToken && { "x-invite-token": inviteToken }),
        },
        body: JSON.stringify({ email: get("email"), password: get("password"), ...(signUp && { name: get("name").trim() || get("email").split("@")[0] }) }),
      });
      // A full load, so nothing from before sign-in stays in the client cache.
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination
      if (res.ok) return window.location.assign("/");
      setError(
        res.status === 429 ? "Too many tries. Wait a minute, then try again."
        : res.status >= 500 ? "The server had a problem. Try again."
        : mode === "setup" ? "Couldn't create the account. Check the setup token and use a password of at least 12 characters."
        : mode === "invite" ? (res.status === 403 ? "Sign-up needs an invite. This link may be used up or expired." : "Couldn't create the account. Use a password of at least 12 characters, or another email.")
        : "Wrong email or password.",
      );
    } catch {
      setError("Couldn't reach the server.");
    }
    setBusy(false);
  }

  async function withGoogle() {
    setBusy(true);
    setError("");
    try {
      if (inviteToken) {
        const held = await fetch("/api/invite/google", { method: "POST", headers: { "Content-Type": "application/json", "x-pennywise": "1" }, body: JSON.stringify({ token: inviteToken }) });
        if (!held.ok) throw new Error("invite");
      }
      const res = await fetch("/api/auth/sign-in/social", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ provider: "google", callbackURL: "/", errorCallbackURL: "/sign-in" }),
      });
      const data = (await res.json().catch(() => ({}))) as { url?: string };
      if (res.ok && data.url?.startsWith("https://")) return window.location.assign(data.url);
      setError(res.status === 429 ? "Too many tries. Wait a minute, then try again." : "Google sign-in didn't start. Try again.");
    } catch (e) {
      setError(e instanceof Error && e.message === "invite" ? "This invite link doesn't work any more. Ask for a new one." : "Couldn't reach the server.");
    }
    setBusy(false);
  }

  return (
    <main className="relative isolate flex min-h-dvh flex-col items-center justify-center px-[calc(var(--safe-left)+1rem)] pt-[calc(var(--safe-top)+1rem)] pb-[calc(var(--safe-bottom)+1rem)]">
      <div aria-hidden="true" className="backdrop pointer-events-none absolute inset-0 -z-10" />
      <div className="w-full max-w-sm">
        <div className="mb-6 flex flex-col items-center gap-3 text-center">
          <AppMark className="size-14" />
          <h1 className="text-3xl font-bold tracking-tight">{title}</h1>
          <p className="text-sm text-muted">{sub}</p>
        </div>
        <Card className="space-y-4">
          {google && mode !== "setup" && (
            <>
              <button type="button" disabled={busy} onClick={() => void withGoogle()}
                className="flex min-h-12 w-full cursor-pointer items-center justify-center gap-3 rounded-full border border-line bg-[color-mix(in_srgb,var(--card)_80%,transparent)] px-5 font-medium disabled:cursor-default disabled:opacity-60">
                <GoogleMark />
                {mode === "invite" ? "Sign up with Google" : "Continue with Google"}
              </button>
              <p className="flex items-center gap-3 text-xs text-muted before:h-px before:flex-1 before:bg-line after:h-px after:flex-1 after:bg-line">or with email</p>
            </>
          )}
          <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); void submit(new FormData(e.currentTarget)); }}>
            {mode === "setup" && <Field label="Setup token" name="token" type="password" autoComplete="off" required hint="SETUP_TOKEN from the server's .env file" />}
            {signUp && <Field label="Your name" name="name" autoComplete="name" maxLength={60} />}
            <Field label="Email" name="email" type="email" autoComplete={signUp ? "email" : "username"} required />
            <Field label="Password" name="password" type="password" required minLength={signUp ? 12 : undefined}
              autoComplete={signUp ? "new-password" : "current-password"} hint={signUp ? "At least 12 characters" : undefined} />
            <p role="alert" className="text-sm text-error empty:hidden">{error}</p>
            <Button className="w-full" disabled={busy}>{busy ? "One moment…" : signUp ? "Create account" : "Sign in"}</Button>
          </form>
        </Card>
        {mode === "sign-in" && <p className="mt-4 text-center text-xs text-muted">New here? Sign-up needs an invite link from whoever runs this site.</p>}
      </div>
    </main>
  );
}
