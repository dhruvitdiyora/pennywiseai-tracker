import Link from "next/link";
import { ActivityList } from "@/components/ActivityList";
import { activityRows } from "@/components/activity-rows";
import { Chips } from "@/components/Chips";
import { type Params, hrefWith } from "@/components/format";
import { Empty } from "@/components/states";
import { PageHeader, buttonClass } from "@/components/ui";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";
import { KINDS, activityDevices, activityList } from "@/server/sync/activity";

export const metadata = { title: "Activity · Kharcha Paani" };

const PAGE = 50;
const KIND_TEXT: Record<(typeof KINDS)[number], string> = { add: "Added", change: "Changed", delete: "Deleted" };
const one = (v: string | string[] | undefined) => (Array.isArray(v) ? v[0] : v) ?? "";

export default async function ActivityPage({ searchParams }: { searchParams: Promise<Params> }) {
  const user = await requireUser();
  const sp = await searchParams;
  const hidden = await amountsHidden();
  const db = await getDb();
  const devices = await activityDevices(db, user.id);
  const device = one(sp.device);
  const kind = KINDS.find((k) => k === one(sp.kind)) ?? null;
  const hideSms = one(sp.sms) === "hide";
  const shown = Math.min(Math.max(Number.parseInt(one(sp.n), 10) || PAGE, PAGE), 1000);
  const deviceOk = device === "web" || devices.some((d) => d.id === device) ? device : "";
  const { entries, hasMore } = await activityList(db, user.id, { device: deviceOk || null, kind, hideSms, limit: shown });
  const href = (changes: Record<string, string | null>) => hrefWith("/settings/activity", sp, { n: null, ...changes });
  const filtered = !!(deviceOk || kind || hideSms);
  return (
    <>
      <PageHeader title="Activity" back={{ href: "/settings", label: "Settings" }} sub="What changed, on your phones and here, newest first. Undo what you didn’t mean." />
      <div className="max-w-3xl">
        <div className="mb-4 space-y-0.5">
          <Chips label="Device" items={[
            { href: href({ device: null }), text: "All devices", current: !deviceOk },
            { href: href({ device: "web" }), text: "Website", current: deviceOk === "web" },
            ...devices.map((d) => ({ href: href({ device: d.id }), text: d.name, current: deviceOk === d.id })),
          ]} />
          <Chips label="Kind" items={[
            { href: href({ kind: null }), text: "All changes", current: !kind },
            ...KINDS.map((k) => ({ href: href({ kind: k }), text: KIND_TEXT[k], current: kind === k })),
          ]} />
          <Chips label="From SMS" items={[
            { href: href({ sms: null }), text: "With SMS", current: !hideSms },
            { href: href({ sms: "hide" }), text: "Hide from SMS", current: hideSms },
          ]} />
        </div>
        {entries.length === 0 ? (
          <Empty>
            {filtered ? "Nothing matches these filters." : "Nothing yet. When you add, change or delete something, here or on your phone, it shows here, and you can undo it."}
            {filtered && <><br /><Link href="/settings/activity" className={`${buttonClass("plain")} mt-4`}>Show everything</Link></>}
          </Empty>
        ) : (
          <>
            <ActivityList rows={activityRows(entries, hidden)} />
            {hasMore && (
              <p className="mt-4 text-center">
                <Link href={hrefWith("/settings/activity", sp, { n: String(shown + PAGE) })} scroll={false} className={buttonClass("plain")}>Load more</Link>
              </p>
            )}
            <p className="mt-4 px-4 text-xs text-muted">Kept for a year. A sync or an import shows as one line. Versions that lost to a newer change are under Conflicts.</p>
          </>
        )}
      </div>
    </>
  );
}
