import Link from "next/link";
import { notFound } from "next/navigation";
import { asOfText } from "@/components/AsOf";
import { formatDayTime } from "@/components/format";
import { Money } from "@/components/money";
import { Balances, Faces, PersonAvatar, rowLink } from "@/components/People";
import { NoData } from "@/components/states";
import { BackLink, Card, CardHead, PageHeader } from "@/components/ui";
import { groupDetail, sides } from "@/core/people";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { peopleData } from "@/server/queries/people";
import { requireUser } from "@/server/session";

export const metadata = { title: "Split group · Kharcha Paani" };

export default async function GroupPage({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireUser();
  const { id } = await params;
  await amountsHidden();
  const view = await peopleData(await getDb(), user.id);
  if (!view) return (<><PageHeader title="Split group" /><NoData /></>);
  const g = /^\d{1,16}$/.test(id) ? groupDetail(view.data, Number(id)) : null;
  if (!g) notFound();
  const { owesYou, youOwe } = sides(g.net);
  return (
    <>
      <BackLink href="/people/groups">Split groups</BackLink>
      <PageHeader title={g.name} sub={asOfText(view.base.backupCreated)} />
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-12">
        <div className="space-y-4 xl:col-span-5">
          <Card>
            <div className="flex items-center justify-between gap-4">
              <span className="flex items-center gap-2 text-sm text-muted"><Faces names={g.members.map((m) => m.name)} />{g.members.length} {g.members.length === 1 ? "person" : "people"}</span>
              <Balances owesYou={owesYou} youOwe={youOwe} className="text-right text-base" />
            </div>
            <p className="mt-3 text-sm text-muted">Everything open with these people, from every bill and loan, per currency.</p>
          </Card>
          <Card>
            <CardHead title="Who owes whom" />
            {g.members.length === 0 ? <p className="text-sm text-muted">No one in this group.</p> : (
              <ul>
                {g.members.map((m) => (
                  <li key={m.personId}>
                    <Link href={`/people/${encodeURIComponent(m.key)}`} className={rowLink}>
                      <PersonAvatar name={m.name} />
                      <span className="min-w-0 flex-1 truncate font-medium">{m.name}</span>
                      <Balances owesYou={m.owesYou} youOwe={m.youOwe} className="shrink-0 text-right" />
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>
        <div className="xl:col-span-7">
          <Card>
            <CardHead title="Bills" />
            {g.bills.length === 0 ? <p className="text-sm text-muted">No bills split with this group yet.</p> : (
              <ul>
                {g.bills.map((b) => (
                  <li key={`${b.bill.sourceId}-${b.lent}`}>
                    <Link href={`/transactions/${b.bill.sourceId}`} className={rowLink}>
                      <span className="min-w-0 flex-1">
                        <span className="block truncate font-medium">{b.bill.merchantName}</span>
                        <span className="block truncate text-sm text-muted">{formatDayTime(b.bill.dateTime)} · <Money amount={b.bill.amount} currency={b.bill.currency} /></span>
                      </span>
                      <span className="shrink-0 text-right text-sm">
                        {b.lent
                          ? <>Others owe you <Money amount={b.amount} currency={b.bill.currency} tone="INCOME" className="font-semibold" /></>
                          : <>You owe <Money amount={b.amount} currency={b.bill.currency} className="font-semibold text-credit" /></>}
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>
      </div>
    </>
  );
}
