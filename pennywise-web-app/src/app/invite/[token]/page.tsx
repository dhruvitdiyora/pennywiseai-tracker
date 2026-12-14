import Link from "next/link";
import { headers } from "next/headers";
import { AuthForm } from "@/components/AuthForm";
import { Card } from "@/components/ui";
import { googleEnabled, userFrom } from "@/server/auth";
import { getDb } from "@/server/db";
import { usableInvite } from "@/server/invites";
import { AppMark } from "@/components/AppMark";

// The token is in the address: don't hand it to Google (or anyone) as a referrer.
export const metadata = { title: "Invite · Kharcha Paani", referrer: "no-referrer" };

function Notice({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <main className="relative isolate flex min-h-dvh flex-col items-center justify-center px-[calc(var(--safe-left)+1rem)] pt-[calc(var(--safe-top)+1rem)] pb-[calc(var(--safe-bottom)+1rem)]">
      <div aria-hidden="true" className="backdrop pointer-events-none absolute inset-0 -z-10" />
      <div className="w-full max-w-sm">
        <div className="mb-6 flex flex-col items-center gap-3 text-center">
          <AppMark className="size-14" />
          <h1 className="text-3xl font-bold tracking-tight">{title}</h1>
        </div>
        <Card className="space-y-4 text-center">{children}</Card>
      </div>
    </main>
  );
}

const linkClass = "inline-flex min-h-11 items-center rounded-full bg-primary px-5 font-medium text-on-primary";

export default async function InvitePage({ params }: PageProps<"/invite/[token]">) {
  const { token } = await params;
  const signedIn = await userFrom(await headers());
  if (signedIn) {
    return (
      <Notice title="You’re signed in">
        <p className="text-muted">This invite is for someone new. Sign out first if you want to make another account with it.</p>
        <Link href="/" className={linkClass}>Go to Kharcha Paani</Link>
      </Notice>
    );
  }
  if (!(await usableInvite(await getDb(), token))) {
    return (
      <Notice title="Invite link not valid">
        <p className="text-muted">It may have been used, revoked or expired. Ask whoever sent it for a new one.</p>
        <Link href="/sign-in" className={linkClass}>Sign in instead</Link>
      </Notice>
    );
  }
  return <AuthForm mode="invite" google={googleEnabled()} inviteToken={token} />;
}
