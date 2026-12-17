import Link from "next/link";
import { Avatar } from "@/components/Avatar";
import { DeleteAccount } from "@/components/DeleteAccount";
import { InstallApp } from "@/components/InstallApp";
import { HideAmounts, SignOut } from "@/components/Nav";
import { Icon, type IconName } from "@/components/icons";
import { SwitchMark } from "@/components/Sheet";
import { type Hue, PageHeader, Pill, RowBody, SectionHead, rowClass } from "@/components/ui";
import { initials } from "@/core/icons";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";
import { listDevices } from "@/server/sync/devices";
import { conflictCount } from "@/server/sync/web";

export const metadata = { title: "Settings · Kharcha Paani" };

function Go({ href, icon, hue, title, sub, value }: { href: string; icon: IconName; hue: Hue; title: string; sub: string; value?: string }) {
  return (
    <li>
      <Link href={href} className={rowClass}>
        <RowBody icon={icon} hue={hue} title={title} sub={sub} end={<>{value && <span className="shrink-0 text-sm text-muted">{value}</span>}<Icon name="chevronRight" className="size-5 text-muted" /></>} />
      </Link>
    </li>
  );
}
function Out({ href, icon, hue, title, sub }: { href: string; icon: IconName; hue: Hue; title: string; sub: string }) {
  return (
    <li>
      <a href={href} target="_blank" rel="noreferrer" className={rowClass}><RowBody icon={icon} hue={hue} title={title} sub={sub} end={<Icon name="external" className="size-5 text-muted" />} /></a>
    </li>
  );
}

export default async function SettingsPage() {
  const user = await requireUser();
  const db = await getDb();
  const [hidden, devices, conflicts] = await Promise.all([amountsHidden(), listDevices(db, user.id), conflictCount(db, user.id)]);
  const name = user.name || user.email.split("@")[0]!;
  return (
    <>
      <PageHeader title="Settings" back={{ href: "/", label: "Home", inRail: true }} />
      <div className="max-w-2xl space-y-4">
        <section aria-label="Your account" className="flex items-center gap-4 rounded-[28px] bg-card p-4">
          <Avatar avatar={initials(name)} size={64} round />
          <div className="min-w-0 flex-1">
            <h2 className="text-xl font-semibold break-words">{name}</h2>
            <p className="truncate text-sm text-muted">{user.email}</p>
            <p className="mt-1"><Pill>{user.role === "admin" ? "Admin" : "Member"}</Pill></p>
          </div>
        </section>

        <section>
          <SectionHead title="Account and sync" />
          <ul className="rows">
            <Go href="/settings/sign-in" icon="lock" hue="blue" title="Sign-in methods" sub="Email and password, Google" />
            <Go href="/settings/phones" icon="phone" hue="teal" title="Phone" sub="The phone this account syncs with" value={devices.length === 1 ? devices[0]!.name : devices.length > 1 ? String(devices.length) : undefined} />
            {conflicts > 0 && <Go href="/settings/conflicts" icon="alert" hue="amber" title="Conflicts" sub="Versions that lost to a newer change" value={String(conflicts)} />}
          </ul>
        </section>

        <section>
          <SectionHead title="Your data" />
          <ul className="rows">
            <Go href="/settings/activity" icon="clock" hue="blue" title="Activity" sub="Everything that changed, here and on your phone, with Undo" />
            <Go href="/settings/categories" icon="grid" hue="purple" title="Categories" sub="Add one, or change a name, colour or kind" />
            <Go href="/import" icon="upload" hue="green" title="Import a backup" sub="Load a file from the Android app, or delete what is here" />
            <Go href="/transactions/trash" icon="trash" hue="red" title="Trash" sub="Restore what was deleted" />
          </ul>
        </section>

        <section>
          <SectionHead title="Privacy" />
          <ul className="rows">
            <li><HideAmounts hidden={hidden} className={rowClass}><RowBody icon={hidden ? "eyeOff" : "eye"} hue="indigo" title="Hide amounts" sub="Show •••• in place of every amount" end={<SwitchMark on={hidden} />} /></HideAmounts></li>
          </ul>
        </section>

        <InstallApp />

        <section>
          <SectionHead title="This site" />
          <ul className="rows">
            {user.role === "admin" && <Go href="/admin" icon="shield" hue="orange" title="Users and invites" sub="Who can use this site" />}
            <Out href="https://github.com/dhruvitdiyora/pennywiseai-tracker" icon="code" hue="grey" title="Source code" sub="Kharcha Paani is open source (AGPL-3.0)" />
            <Out href="/licenses/google-sans-flex-OFL.txt" icon="note" hue="grey" title="Typeface licence" sub="Google Sans Flex, SIL Open Font License" />
          </ul>
        </section>

        <ul className="rows pt-2">
          <li><SignOut className={rowClass}><RowBody icon="logout" title="Sign out" sub="On this device" end={null} /></SignOut></li>
          {user.role === "admin" ? (
            <li className={`${rowClass} hover:bg-card!`}><RowBody icon="info" title="Your account can’t be deleted here" sub="You’re the admin of this site." end={null} /></li>
          ) : <li><DeleteAccount /></li>}
        </ul>
      </div>
    </>
  );
}
