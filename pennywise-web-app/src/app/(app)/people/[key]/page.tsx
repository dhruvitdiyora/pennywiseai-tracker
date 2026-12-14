import Link from "next/link";
import { notFound } from "next/navigation";
import { asOfText } from "@/components/AsOf";
import { formatDay, formatDayTime } from "@/components/format";
import { Money, formatMoney } from "@/components/money";
import { Balances, PersonAvatar, rowLink } from "@/components/People";
import { SettleUp } from "@/components/SettleUp";
import { NoData } from "@/components/states";
import { BackLink, Card, CardHead, PageHeader, Pill } from "@/components/ui";
import { personDetail } from "@/core/people";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { peopleData } from "@/server/queries/people";
import { requireUser } from "@/server/session";

export const metadata = { title: "Person · Kharcha Paani" };

const day = (v: string | null) => (v ? formatDay(v.slice(0, 10)) : null);

export default async function PersonPage({ params }: { params: Promise<{ key: string }> }) {
  const user = await requireUser();
  const { key: raw } = await params;
  const hidden = await amountsHidden();
  const view = await peopleData(await getDb(), user.id);
  if (!view) return (<><PageHeader title="Person" /><NoData /></>);
  let key = raw;
  try { key = decodeURIComponent(raw); } catch { /* as it came */ }
  const p = personDetail(view.data, key);
  if (!p) notFound();
  const groupName = new Map(view.data.groups.map((g) => [g.id, g.name]));
  const open = [
    ...[...p.owesYou].map(([c, a]) => `owes you ${formatMoney(hidden, a, c)}`),
    ...[...p.youOwe].map(([c, a]) => `you owe ${formatMoney(hidden, a, c)}`),
  ];
  return (
    <>
      <BackLink href="/people">People</BackLink>
      <PageHeader title={p.name} sub={asOfText(view.base.backupCreated)}>
        {p.open > 0 && <SettleUp personKey={p.key} name={p.name} balances={open} />}
      </PageHeader>

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-12">
        <div className="space-y-4 xl:col-span-7">
          <Card>
            <div className="flex items-center gap-4">
              <PersonAvatar name={p.name} size={56} />
              <div className="min-w-0 flex-1">
                <p className="text-sm text-muted">{p.open > 0 ? `${p.open} open ${p.open === 1 ? "loan" : "loans"}` : "Nothing open"}</p>
                <Balances owesYou={p.owesYou} youOwe={p.youOwe} className="!items-start text-base" />
              </div>
            </div>
            {p.groups.length > 0 && (
              <p className="mt-4 flex flex-wrap items-center gap-2 text-sm text-muted">
                In {p.groups.map((g) => <Link key={g.id} href={`/people/groups/${g.id}`} className="glass rounded-full px-3 py-1 font-medium text-primary">{g.name}</Link>)}
              </p>
            )}
          </Card>

          <Card>
            <CardHead title="Loans" />
            {p.loans.length === 0 ? <p className="text-sm text-muted">No loans with {p.name}.</p> : (
              <ul>
                {p.loans.map((l) => (
                  <li key={l.id} className="flex min-h-14 items-center justify-between gap-3 border-t border-line/60 py-3 first:border-t-0 first:pt-0">
                    <span className="min-w-0">
                      <span className="block font-medium">{l.direction === "LENT" ? "You lent" : "You borrowed"} <Money amount={l.originalAmount} currency={l.currency} /></span>
                      <span className="block text-sm text-muted">
                        {[day(l.createdAt), l.note].filter(Boolean).join(" · ")}
                      </span>
                    </span>
                    <span className="shrink-0 text-right">
                      {l.status === "SETTLED" ? <Pill>Settled{l.settledAt ? ` ${day(l.settledAt)}` : ""}</Pill> : (
                        <>
                          <Money amount={l.remainingAmount} currency={l.currency} tone={l.direction === "LENT" ? "INCOME" : undefined}
                            className={`font-semibold ${l.direction === "BORROWED" ? "text-credit" : ""}`} />
                          <span className="block text-xs text-muted">{l.direction === "LENT" ? "still owed to you" : "you still owe"}</span>
                        </>
                      )}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>

        <div className="space-y-4 xl:col-span-5">
          {p.shares.length > 0 && (
            <Card>
              <CardHead title="Their shares of your bills" />
              <ul>
                {p.shares.map((x) => (
                  <li key={`${x.bill.sourceId}-${x.loan.id}`}>
                    <Link href={`/transactions/${x.bill.sourceId}`} className={rowLink}>
                      <span className="min-w-0 flex-1">
                        <span className="block truncate font-medium">{x.bill.merchantName}</span>
                        <span className="block truncate text-sm text-muted">
                          {formatDayTime(x.bill.dateTime)}{x.groupId != null && groupName.has(x.groupId) ? ` · ${groupName.get(x.groupId)}` : ""}
                        </span>
                      </span>
                      <span className="shrink-0 text-right">
                        <Money amount={x.amount} currency={x.bill.currency} tone="INCOME" className="font-semibold" />
                        <span className="block text-xs text-muted">of <Money amount={x.bill.amount} currency={x.bill.currency} />{x.loan.status === "SETTLED" ? " · settled" : ""}</span>
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            </Card>
          )}
          {p.paidForYou.length > 0 && (
            <Card>
              <CardHead title={`Bills ${p.name} paid for you`} />
              <ul>
                {p.paidForYou.map((x) => (
                  <li key={x.bill.sourceId}>
                    <Link href={`/transactions/${x.bill.sourceId}`} className={rowLink}>
                      <span className="min-w-0 flex-1">
                        <span className="block truncate font-medium">{x.bill.merchantName}</span>
                        <span className="block truncate text-sm text-muted">
                          {formatDayTime(x.bill.dateTime)}{x.groupId != null && groupName.has(x.groupId) ? ` · ${groupName.get(x.groupId)}` : ""}
                        </span>
                      </span>
                      <span className="shrink-0 text-right">
                        <Money amount={x.amount} currency={x.bill.currency} className="font-semibold text-credit" />
                        <span className="block text-xs text-muted">your part of <Money amount={x.billTotal} currency={x.bill.currency} />{x.loan.status === "SETTLED" ? " · settled" : ""}</span>
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            </Card>
          )}
          {p.shares.length === 0 && p.paidForYou.length === 0 && (
            <Card><p className="text-sm text-muted">No split bills with {p.name}.</p></Card>
          )}
        </div>
      </div>
    </>
  );
}
