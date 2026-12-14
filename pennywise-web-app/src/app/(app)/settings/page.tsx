import Link from "next/link";
import { DeleteAccount } from "@/components/DeleteAccount";
import { InstallApp } from "@/components/InstallApp";
import { Phones } from "@/components/Phones";
import { SignOut } from "@/components/Nav";
import { Icon } from "@/components/icons";
import { Card, CardHead, PageHeader, Pill } from "@/components/ui";
import { googleEnabled } from "@/server/auth";
import { getDb } from "@/server/db";
import { requireUser } from "@/server/session";
import { listDevices } from "@/server/sync/devices";
import { conflictCount } from "@/server/sync/web";
import { signInMethods } from "@/server/users";

export const metadata = { title: "Settings · Kharcha Paani" };

function Method({ name, linked, note }: { name: string; linked: boolean; note: string }) {
  return (
    <li className="flex min-h-14 items-center gap-3 py-2">
      <span className="min-w-0 flex-1">
        <span className="block font-medium">{name}</span>
        <span className="block text-sm text-muted">{note}</span>
      </span>
      <Pill>{linked ? "Linked" : "Not linked"}</Pill>
    </li>
  );
}

export default async function SettingsPage() {
  const user = await requireUser();
  const db = await getDb();
  const [methods, devices, conflicts] = await Promise.all([signInMethods(db, user.id), listDevices(db, user.id), conflictCount(db, user.id)]);
  const phones = devices.map((d) => ({ id: d.id, name: d.name, paired: d.createdAt.toISOString(), lastSeen: d.lastSeenAt?.toISOString() ?? null, method: d.signInMethod }));
  const google = methods.includes("google");
  return (
    <>
      <PageHeader title="Settings" sub="Your account on this site" />
      <div className="grid grid-cols-1 items-start gap-4 xl:grid-cols-2">
        <Card>
          <CardHead title="Account" />
          <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-2 text-sm">
            <dt className="text-muted">Name</dt><dd className="min-w-0 truncate">{user.name || "—"}</dd>
            <dt className="text-muted">Email</dt><dd className="min-w-0 truncate">{user.email}</dd>
            <dt className="text-muted">Role</dt><dd>{user.role === "admin" ? "Admin" : "Member"}</dd>
          </dl>
          {user.role === "admin" && (
            <Link href="/admin" className="mt-4 inline-flex min-h-11 items-center gap-2 rounded-full bg-high px-5 font-medium">
              <Icon name="person" />Users and invites
            </Link>
          )}
        </Card>
        <Card>
          <CardHead title="Sign-in methods" />
          <ul className="divide-y divide-line/60">
            <Method name="Email and password" linked={methods.includes("credential")} note={methods.includes("credential") ? "Sign in with your email and password." : "You signed up with Google, so there's no password."} />
            {(googleEnabled() || google) && (
              <Method name="Google" linked={google} note={google ? "Sign in with your Google account." : "Choose Google on the sign-in page: a Google account with this same email is added on its own."} />
            )}
          </ul>
        </Card>
        <InstallApp className="xl:col-span-2" />
        <Phones phones={phones} conflicts={conflicts} />
        <Card className="xl:col-span-2">
          <CardHead title="Categories" />
          <p className="-mt-2 mb-4 text-sm text-muted">Add a category, or change one&rsquo;s name, colour or kind. A connected phone gets the change at its next sync.</p>
          <Link href="/settings/categories" className="inline-flex min-h-11 items-center gap-2 rounded-full bg-high px-5 font-medium">
            <Icon name="tag" />Manage categories
          </Link>
        </Card>
        <Card className="xl:col-span-2">
          <CardHead title="Import a backup" />
          <p className="-mt-2 mb-4 text-sm text-muted">Load a backup file from the Android app, see what is stored on this site, or delete it.</p>
          <Link href="/import" className="inline-flex min-h-11 items-center gap-2 rounded-full bg-high px-5 font-medium">
            <Icon name="upload" />Import a backup
          </Link>
        </Card>
        <Card className="lg:hidden"><SignOut className="flex min-h-11 items-center gap-3" /></Card>
        <Card className="xl:col-span-2">
          <CardHead title="Delete account" />
          {user.role === "admin" ? (
            <p className="text-sm text-muted">You&rsquo;re the admin of this site, so your account can&rsquo;t be deleted here.</p>
          ) : (
            <>
              <p className="mb-4 text-sm text-muted">Removes your account and all your data from this site. It can&rsquo;t be undone.</p>
              <DeleteAccount />
            </>
          )}
        </Card>
      </div>
      <p className="mt-6 text-center text-sm text-muted">
        Kharcha Paani is open source (AGPL-3.0). <a href="https://github.com/dhruvitdiyora/pennywiseai-tracker" target="_blank" rel="noreferrer" className="font-medium text-primary">See the source code</a>
      </p>
    </>
  );
}
