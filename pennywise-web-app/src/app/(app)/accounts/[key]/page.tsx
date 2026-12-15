import { notFound } from "next/navigation";
import { asOfText } from "@/components/AsOf";
import { Avatar } from "@/components/Avatar";
import { Chips } from "@/components/Chips";
import { LineChart } from "@/components/plot";
import { Icon } from "@/components/icons";
import { Money, formatMoney } from "@/components/money";
import { NoData, Empty } from "@/components/states";
import { Pager, TxList } from "@/components/TxList";
import { Card, MoreLink, PageHeader, Pill, SectionHead, Tile } from "@/components/ui";
import { formatDay, formatDayTime, formatShortDay, hrefWith } from "@/components/format";
import { dec } from "@/core/decimal";
import { accountAvatar } from "@/core/icons";
import { getDb } from "@/server/db";
import { ACCOUNT_RANGES, type AccountRange, accountDetail, typeLabel } from "@/server/queries/accounts";
import { accountLabel, loadBase } from "@/server/queries/common";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";
import { decodeSegment } from "@/lib/params";

export const metadata = { title: "Account · Kharcha Paani" };
const BACK = { href: "/accounts", label: "Accounts" };

export default async function AccountPage({ params, searchParams }: {
  params: Promise<{ key: string }>; searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const user = await requireUser();
  const [{ key }, sp] = await Promise.all([params, searchParams]);
  const hidden = await amountsHidden();
  const db = await getDb();
  const d = await accountDetail(db, user.id, decodeSegment(key), sp);
  if (!d) {
    if (!(await loadBase(db, user.id))) return (<><PageHeader title="Account" back={BACK} /><NoData /></>);
    notFound();
  }
  const a = d.account;
  const path = `/accounts/${encodeURIComponent(a.key)}`;
  const name = accountLabel({ bankName: a.bankName, accountLast4: a.last4 });
  const sub = [typeLabel(a.type), a.group, a.profile].filter(Boolean).join(" · ");
  const used = a.isCard && a.creditLimit && dec(a.creditLimit).gt(0) ? Math.min(100, Math.max(0, Number(dec(a.balance).div(dec(a.creditLimit)).times(100).toFixed(1)))) : null;
  const asOf = asOfText(d.base);
  const t = d.totals;
  const loss = t.net.isNegative();
  const est = t.estimated && !hidden && <span className="text-xs font-medium text-muted">est. </span>;
  return (
    <>
      <PageHeader title={a.label} back={BACK} />

      <div className="grid grid-cols-1 items-start gap-x-6 gap-y-4 xl:grid-cols-12">
        <div className="space-y-4 xl:sticky xl:top-16 xl:col-span-6">
          <Card>
            <p className="text-sm font-medium text-muted">{a.isCard ? "Outstanding" : a.isLoan ? "Owed" : "Current balance"}</p>
            <p className="rounded-type text-[clamp(28px,9vw,36px)] leading-12 font-bold"><Money amount={a.balance} currency={a.currency} tone={a.isCard ? "CREDIT" : a.isLoan ? "LOAN" : undefined} fit={14} /></p>
            <div className="mt-5 flex items-end justify-between gap-4">
              <p className="min-w-0 text-sm"><span className="block font-semibold break-words">{name}</span><span className="block text-muted">{sub}</span><span className="block text-xs text-muted">As of {formatDayTime(a.updated)}</span></p>
              <Avatar avatar={accountAvatar(a.bankName)} size={52} />
            </div>
            {a.isCard && a.creditLimit && (
              <div className="mt-4 text-sm">
                <p className="flex justify-between gap-3 text-muted"><span>Credit limit <Money amount={a.creditLimit} currency={a.currency} className="font-semibold text-text" /></span>{used != null && !hidden && <span>{used}% used</span>}</p>
                {used != null && !hidden && <div className="mt-2 h-2 overflow-hidden rounded-full bg-high" role="presentation"><div className="h-full rounded-full bg-credit" style={{ width: `${used}%` }} /></div>}
              </div>
            )}
            {(a.hidden || a.archived || a.ignored || !d.countsInNetWorth) && (
              <p className="mt-4 flex flex-wrap gap-1">
                {a.hidden && <Pill>Hidden on the phone</Pill>}
                {a.archived && <Pill>Archived</Pill>}
                {a.ignored && <Pill>Not tracked</Pill>}
                {!d.countsInNetWorth && <Pill>Not in net worth</Pill>}
              </p>
            )}
            {a.note && <p className="mt-4 rounded-2xl bg-high px-4 py-3 text-sm whitespace-pre-line">{a.note}</p>}
          </Card>

          <Chips label="Period" items={(Object.keys(ACCOUNT_RANGES) as AccountRange[]).map((r) => ({ href: hrefWith(path, sp, { range: r === "30d" ? null : r }), text: ACCOUNT_RANGES[r], current: d.range === r }))} />

          <Card>
            <div className="mb-4 flex items-center gap-3"><Icon name="bars" className="size-6 text-muted" /><h2 className="font-semibold">Balance trend</h2></div>
            {d.history.length < 2 ? <p className="text-sm text-muted">{d.history.length === 0 ? "No balance recorded in this period." : "Only one balance recorded in this period."}</p> : (
              <LineChart title={`${a.label}: balance over time`} head={["Date", "Balance"]} axis={hidden ? null : { currency: a.currency }}
                points={d.history.map((h) => ({ label: formatDay(h.at), tick: formatShortDay(h.at), value: Number(h.balance), text: formatMoney(hidden, dec(h.balance), a.currency) }))} />
            )}
          </Card>

          <section aria-label={`Totals, ${ACCOUNT_RANGES[d.range]}`}>
            <dl className="totals trio">
              <Tile icon="income" label={a.isCard ? "Money in" : "Income"} tone="text-income">{est}<Money amount={t.income} currency={t.currency} tone="INCOME" fit={10} /></Tile>
              <Tile icon="expense" label="Expenses" tone="text-expense">{est}<Money amount={t.expenses} currency={t.currency} tone="EXPENSE" fit={10} /></Tile>
              <Tile icon="net" label="Net" tone={t.net.isZero() ? "text-muted" : loss ? "text-expense" : "text-income"}>{est}<Money amount={t.net} currency={t.currency} tone={t.net.isZero() ? undefined : loss ? "EXPENSE" : "INCOME"} sign={t.net.gt(0) ? "+" : ""} fit={10} /></Tile>
            </dl>
            {t.leftOut.length > 0 && <p className="mt-2 px-3 text-sm text-muted">Left out for lack of a rate to {t.currency}: {t.leftOut.join(", ")}.</p>}
          </section>
        </div>

        <section className="min-w-0 xl:col-span-6">
          <SectionHead title={`Transactions (${d.count.toLocaleString("en-IN")})`}>
            {d.count > 0 && <MoreLink href={`/transactions?account=${encodeURIComponent(a.key)}&period=all&profile=all`}>Filter and total</MoreLink>}
          </SectionHead>
          {d.rows.length === 0 ? <Empty>No transactions on this account {d.range === "all" ? "yet" : `in the ${ACCOUNT_RANGES[d.range].toLowerCase()}`}.</Empty> : (
            <>
              <TxList rows={d.rows} label={`Transactions on ${a.label}`} />
              <Pager page={d.page} pages={d.pages} href={(p) => hrefWith(path, sp, { page: String(p) })} />
            </>
          )}
        </section>
      </div>
      {asOf && <p className="mt-5 text-center text-xs text-muted">{asOf}</p>}
    </>
  );
}
