import Link from "next/link";
import { notFound } from "next/navigation";
import { asOfText } from "@/components/AsOf";
import { formatDay } from "@/components/format";
import { Money, formatMoney } from "@/components/money";
import { Balances, PersonAvatar, rowLink } from "@/components/People";
import { SettleLoan } from "@/components/SettleLoan";
import { SettleUp } from "@/components/SettleUp";
import { settleText } from "@/components/settle-text";
import { Empty, NoData } from "@/components/states";
import { Card, IconTile, PageHeader, Pill, RowBody, SectionHead, rowClass } from "@/components/ui";
import { personDetail } from "@/core/people";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { peopleData } from "@/server/queries/people";
import { requireUser } from "@/server/session";

export const metadata = { title: "Person · Kharcha Paani" };
const BACK = { href: "/people", label: "People" };

const day = (v: string | null) => (v ? formatDay(v.slice(0, 10)) : null);

export default async function PersonPage({ params }: { params: Promise<{ key: string }> }) {
  const user = await requireUser();
  const { key: raw } = await params;
  const hidden = await amountsHidden();
  const view = await peopleData(await getDb(), user.id);
  if (!view) return (<><PageHeader title="Person" back={BACK} /><NoData /></>);
  let key = raw;
  try { key = decodeURIComponent(raw); } catch { /* as it came */ }
  const p = personDetail(view.data, key);
  if (!p) notFound();
  const groupName = new Map(view.data.groups.map((g) => [g.id, g.name]));
  const open = [
    ...[...p.owesYou].map(([c, a]) => `owes you ${formatMoney(hidden, a, c)}`),
    ...[...p.youOwe].map(([c, a]) => `you owe ${formatMoney(hidden, a, c)}`),
  ];
  const asOf = asOfText(view.base);
  type Bill = (typeof p.shares)[number]["bill"];
  type Loan = (typeof p.loans)[number];
  /** Settle for one open loan, on its own row or on a bill it holds; the confirm names the loan's other bills. */
  const onLoans = [...p.shares, ...p.paidForYou];
  const settle = (loan: Loan, from?: { item: (typeof onLoans)[number]; owed: boolean }) => (
    <SettleLoan loanId={loan.id} seen={loan.updatedAt} name={p.name} {...settleText(hidden, p.name, loan, onLoans, from)} />
  );
  /** A split bill: whose share or part it is, and of how much; Settle while its loan is open. */
  const bill = (x: { bill: Bill; amount: string; loan: Loan; groupId: number | null }, owed: boolean, whole: string) => (
    <div className="flex items-center">
      <Link href={`/transactions/${x.bill.sourceId}`} className={`${rowLink} min-w-0 flex-1`}>
        <IconTile icon="receipt" />
        <span className="min-w-0 flex-1">
          <span className="block truncate font-medium">{x.bill.merchantName}</span>
          <span className="block text-sm text-muted">{formatDay(x.bill.dateTime)}{x.groupId != null && groupName.has(x.groupId) ? ` · ${groupName.get(x.groupId)}` : ""}</span>
        </span>
        <span className="shrink-0 text-right">
          <Money amount={x.amount} currency={x.bill.currency} className={`font-semibold ${owed ? "text-income" : "text-credit"}`} />
          <span className="block text-xs text-muted">of <Money amount={whole} currency={x.bill.currency} />{x.loan.status === "SETTLED" ? " · settled" : ""}</span>
        </span>
      </Link>
      {x.loan.status !== "SETTLED" && (
        <span className="shrink-0 pr-3">
          {settle(x.loan, { item: x, owed })}
        </span>
      )}
    </div>
  );
  return (
    <>
      <PageHeader title={p.name} back={BACK} />

      <div className="grid grid-cols-1 items-start gap-x-6 gap-y-4 xl:grid-cols-2">
        <div className="space-y-4">
          <Card className="p-5!">
            <div className="flex items-center gap-4">
              <PersonAvatar name={p.name} size={64} />
              <div className="min-w-0 flex-1">
                <Balances owesYou={p.owesYou} youOwe={p.youOwe} className="text-xl" />
                <p className="mt-1"><Pill>{p.open > 0 ? `${p.open} open ${p.open === 1 ? "loan" : "loans"}` : "Nothing open"}</Pill></p>
              </div>
            </div>
            {p.open > 0 && <div className="mt-4"><SettleUp personKey={p.key} name={p.name} balances={open} /></div>}
          </Card>
          {p.groups.length > 0 && (
            <ul className="rows">{p.groups.map((g) => <li key={g.id}><Link href={`/people/groups/${g.id}`} className={rowClass}><RowBody icon="people" hue="indigo" title={g.name} sub="Split group" /></Link></li>)}</ul>
          )}

          <section>
            <SectionHead title="Loans" />
            {p.loans.length === 0 ? <Empty>No loans with {p.name}.</Empty> : (
              <ul className="rows">
                {p.loans.map((l) => (
                  <li key={l.id} className="flex min-h-18 items-center gap-3 p-3">
                    <IconTile icon={l.direction === "LENT" ? "arrowUp" : "arrowDown"} hue={l.direction === "LENT" ? "green" : "orange"} />
                    <span className="min-w-0 flex-1">
                      <span className="block font-medium">{l.direction === "LENT" ? "You lent" : "You borrowed"} <Money amount={l.originalAmount} currency={l.currency} /></span>
                      <span className="block text-sm text-muted">{[day(l.createdAt), l.note].filter(Boolean).join(" · ")}</span>
                    </span>
                    <span className="shrink-0 text-right">
                      {l.status === "SETTLED" ? <><span className="block text-sm text-muted">Settled</span>{l.settledAt && <span className="block text-xs text-muted">{day(l.settledAt)}</span>}</> : (
                        <>
                          <Money amount={l.remainingAmount} currency={l.currency} className={`font-semibold ${l.direction === "BORROWED" ? "text-credit" : "text-income"}`} />
                          <span className="block text-xs text-muted">{l.direction === "LENT" ? "Owed to you" : "You owe"}</span>
                        </>
                      )}
                    </span>
                    {l.status !== "SETTLED" && settle(l)}
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>

        <div className="space-y-4">
          {p.shares.length > 0 && (
            <section>
              <SectionHead title="Their shares of your bills" />
              <ul className="rows">{p.shares.map((x) => <li key={`${x.bill.sourceId}-${x.loan.id}`}>{bill(x, true, x.bill.amount)}</li>)}</ul>
            </section>
          )}
          {p.paidForYou.length > 0 && (
            <section>
              <SectionHead title={`Bills ${p.name} paid for you`} />
              <ul className="rows">{p.paidForYou.map((x) => <li key={x.bill.sourceId}>{bill(x, false, x.billTotal)}</li>)}</ul>
            </section>
          )}
          {p.shares.length === 0 && p.paidForYou.length === 0 && <section><SectionHead title="Split bills" /><Empty>No split bills with {p.name}.</Empty></section>}
        </div>
      </div>
      {asOf && <p className="mt-5 text-center text-xs text-muted">{asOf}</p>}
    </>
  );
}
