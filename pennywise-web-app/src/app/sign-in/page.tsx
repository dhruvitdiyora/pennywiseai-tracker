import { redirect } from "next/navigation";
import { AuthForm } from "@/components/AuthForm";
import { NEEDS_INVITE, NEEDS_INVITE_CODE, googleEnabled, hasUsers } from "@/server/auth";
import { getDb } from "@/server/db";

export const metadata = { title: "Sign in · Kharcha Paani" };

/** What a failed Google sign-in comes back with (`?error=`), in plain words. */
function googleError(code: string | undefined): string | undefined {
  if (!code) return undefined;
  if (code === NEEDS_INVITE_CODE) return `${NEEDS_INVITE} Open the invite link you were sent, then choose Google there.`;
  if (code === "email_not_found") return "Google didn't share a confirmed email address, so it can't be used here.";
  if (code === "account_not_linked" || code === "unable_to_link_account") return "That Google account couldn't be added to your account. Sign in with your password.";
  return "Google sign-in didn't work. Try again.";
}

export default async function Page({ searchParams }: PageProps<"/sign-in">) {
  if (!(await hasUsers(await getDb()))) redirect("/setup");
  const { error } = await searchParams;
  return <AuthForm mode="sign-in" google={googleEnabled()} notice={googleError(typeof error === "string" ? error.slice(0, 60) : undefined)} />;
}
