import type { IconName } from "@/components/icons";
import { type Hue, PageHeader, Pill, RowBody } from "@/components/ui";
import { googleEnabled } from "@/server/auth";
import { getDb } from "@/server/db";
import { requireUser } from "@/server/session";
import { signInMethods } from "@/server/users";

export const metadata = { title: "Sign-in methods · Kharcha Paani" };

const Method = ({ icon, hue, name, linked, note }: { icon: IconName; hue: Hue; name: string; linked: boolean; note: string }) => (
  <li className="flex min-h-18 items-center gap-3 p-3"><RowBody icon={icon} hue={hue} title={name} sub={note} end={<Pill>{linked ? "Linked" : "Not linked"}</Pill>} /></li>
);

export default async function SignInMethodsPage() {
  const user = await requireUser();
  const methods = await signInMethods(await getDb(), user.id);
  const password = methods.includes("credential"), google = methods.includes("google");
  return (
    <>
      <PageHeader title="Sign-in methods" back={{ href: "/settings", label: "Settings" }} />
      <ul className="rows max-w-2xl">
        <Method icon="lock" hue="blue" name="Email and password" linked={password} note={password ? "Sign in with your email and password." : "You signed up with Google, so there’s no password."} />
        {(googleEnabled() || google) && (
          <Method icon="person" hue="red" name="Google" linked={google} note={google ? "Sign in with your Google account." : "Choose Google on the sign-in page: a Google account with this same email is added on its own."} />
        )}
      </ul>
    </>
  );
}
