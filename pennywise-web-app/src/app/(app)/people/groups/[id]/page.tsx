import Link from "next/link";
import { notFound } from "next/navigation";
import { asOfText } from "@/components/AsOf";
import { formatDay } from "@/components/format";
import { Money } from "@/components/money";
import { Balances, Faces, PersonAvatar, rowLink } from "@/components/People";
import { Empty, NoData } from "@/components/states";
import { Card, IconTile, PageHeader, SectionHead } from "@/components/ui";
import { groupDetail, sides } from "@/core/people";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { peopleData } from "@/server/queries/people";
import { requireUser } from "@/server/session";

export const metadata = { title: "Split group · Kharcha Paani" };
const BACK = { href: "/people/groups", label: "Split groups" };

export default async function GroupPage({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireUser();
  const { id } = await params;
  await amountsHidden();
  const view = await peopleData(await getDb(), user.id);
  if (!view) return (<><PageHeader title="Split group" back={BACK} /><NoData /></>);
  const g = /^\d{1,16}$/.test(id) ? groupDetail(view.data, Number(id)) : null;
  if (!g) notFound();
  const asOf = asOfText(view.base);
  return (
    <>
      <PageHeader title={g.name} back={BACK} />
      <div className="grid grid-cols-1 items-start gap-x-6 gap-y-4 xl:grid-cols-2">
        <div className="space-y-4">
          <Card>
            <div className="flex flex-wrap items-center justify-between gap-4">
              <span className="flex items-center gap-2 text-sm text-muted"><Faces names={g.members.map((m) => m.name)} size={34} />{g.members.length} {g.members.length === 1 ? "person" : "people"}</span>
              <Balances {...sides(g.net)} className="text-right text-lg" />
            </div>
          </Card>
          <section>
            <SectionHead title="Open balances" note="Everything between you, not only this group." />
            {g.members.length === 0 ? <Empty>No one in this group.</Empty> : (
              <ul className="rows">
                {g.members.map((m) => (
                  <li key={m.personId}>
                    <Link href={`/people/${encodeURIComponent(m.key)}`} className={rowLink}>
                      <PersonAvatar name={m.name} />
                      <span className="min-w-0 flex-1 font-medium break-words">{m.name}</span>
                      <Balances owesYou={m.owesYou} youOwe={m.youOwe} className="shrink-0 text-right" />
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>
        <section>
          <SectionHead title="Bills" />
          {g.bills.length === 0 ? <Empty>No bills split with this group yet.</Empty> : (
            <ul className="rows">
              {g.bills.map((b) => (
                <li key={`${b.bill.sourceId}-${b.lent}`}>
                  <Link href={`/transactions/${b.bill.sourceId}`} className={rowLink}>
                    <IconTile icon="receipt" />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-medium">{b.bill.merchantName}</span>
                      <span className="block text-sm text-muted">{formatDay(b.bill.dateTime)} · <Money amount={b.bill.amount} currency={b.bill.currency} /></span>
                    </span>
                    {/* What is left of it from its open loans (core/people.ts, openOfShare), then Settled. */}
                    <span className="shrink-0 text-right">
                      {b.left.isZero() ? (
                        <>
                          <span className="block text-sm font-semibold text-muted">Settled</span>
                          <span className="block text-xs text-muted"><Money amount={b.amount} currency={b.bill.currency} /> {b.lent ? "shared" : "your part"}</span>
                        </>
                      ) : (
                        <>
                          <Money amount={b.left} currency={b.bill.currency} className={`font-semibold ${b.lent ? "text-income" : "text-credit"}`} />
                          <span className="block text-xs text-muted">
                            {b.lent ? "Others owe you" : "You owe"}{!b.left.equals(b.amount) && <> · of <Money amount={b.amount} currency={b.bill.currency} /></>}
                          </span>
                        </>
                      )}
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
      {asOf && <p className="mt-5 text-center text-xs text-muted">{asOf}</p>}
    </>
  );
}
