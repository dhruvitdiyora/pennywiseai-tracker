import Link from "next/link";
import { notFound } from "next/navigation";
import { asOfText } from "@/components/AsOf";
import { Avatar } from "@/components/Avatar";
import { LineChart } from "@/components/plot";
import { Icon } from "@/components/icons";
import { Money, formatMoney } from "@/components/money";
import { NoData, Empty } from "@/components/states";
import { Pager, TxList } from "@/components/TxList";
import { BackLink, Card, CardHead, PageHeader, Pill, Tile } from "@/components/ui";
import { formatDay, formatDayTime, formatShortDay, hrefWith } from "@/components/format";
import { dec } from "@/core/decimal";
import { accountAvatar } from "@/core/icons";
import { getDb } from "@/server/db";
import { accountDetail, typeLabel } from "@/server/queries/accounts";
import { accountLabel, loadBase } from "@/server/queries/common";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";
import { decodeSegment } from "@/lib/params";

export const metadata = { title: "Account · Kharcha Paani" };

export default async function AccountPage({ params, searchParams }: {
  params: Promise<{ key: string }>; searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const user = await requireUser();
  const [{ key }, sp] = await Promise.all([params, searchParams]);
  const hidden = await amountsHidden();
  const db = await getDb();
  const d = await accountDetail(db, user.id, decodeSegment(key), sp);
  if (!d) {
    if (!(await loadBase(db, user.id))) return (<><PageHeader title="Account" /><NoData /></>);
    notFound();
  }
  const a = d.account;
  const path = `/accounts/${encodeURIComponent(a.key)}`;
  const name = accountLabel({ bankName: a.bankName, accountLast4: a.last4 });
  const sub = [typeLabel(a.type), a.label !== name ? name : null, a.group, a.profile].filter(Boolean).join(" · ");
  const used = a.isCard && a.creditLimit && dec(a.creditLimit).gt(0) ? Math.min(100, Math.max(0, Number(dec(a.balance).div(dec(a.creditLimit)).times(100).toFixed(1)))) : null;
  return (
    <>
      <BackLink href="/accounts">Accounts</BackLink>
      <PageHeader title={a.label} sub={asOfText(d.base.backupCreated)} />

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-12">
        <Card className="xl:col-span-5">
          <div className="flex items-center gap-4">
            <Avatar avatar={accountAvatar(a.bankName)} size={56} />
            <div className="min-w-0">
              <p className="text-sm text-muted">{sub}</p>
              <p className="text-4xl font-bold tracking-tight"><Money amount={a.balance} currency={a.currency} tone={a.isCard ? "CREDIT" : a.isLoan ? "LOAN" : undefined} /></p>
            </div>
          </div>
          <div className="mt-4 grid grid-cols-[repeat(auto-fill,minmax(9rem,1fr))] gap-2 text-sm">
            <Tile label={a.isCard ? "Outstanding as of" : a.isLoan ? "Owed as of" : "Balance as of"}>{formatDayTime(a.updated)}</Tile>
            {a.isCard && a.creditLimit && <Tile label="Credit limit"><Money amount={a.creditLimit} currency={a.currency} /></Tile>}
          </div>
          {used != null && !hidden && (
            <div className="mt-4">
              <div className="flex justify-between text-xs text-muted"><span>Limit used</span><span>{used}%</span></div>
              <div className="mt-1 h-2 overflow-hidden rounded-full bg-[color-mix(in_srgb,var(--text)_10%,transparent)]" role="presentation">
                <div className="h-full rounded-full bg-credit" style={{ width: `${used}%` }} />
              </div>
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
          {a.note && <p className="mt-4 rounded-2xl bg-[color-mix(in_srgb,var(--text)_5%,transparent)] p-3 text-sm whitespace-pre-line">{a.note}</p>}
        </Card>

        <Card className="xl:col-span-7">
          <CardHead title="Balance trend" />
          {d.history.length < 2 ? <p className="text-muted">Only one balance recorded so far.</p> : (
            <LineChart title={`${a.label}: balance over time`} color={a.isCard ? "var(--credit)" : a.isLoan ? "var(--loan)" : "var(--primary)"}
              head={["Date", "Balance"]} axis={hidden ? null : { currency: a.currency }}
              points={d.history.map((h) => ({ label: formatDay(h.at), tick: formatShortDay(h.at), value: Number(h.balance), text: formatMoney(hidden, dec(h.balance), a.currency) }))} />
          )}
        </Card>

        <Card className="xl:col-span-12">
          <CardHead title="Transactions">
            <Link className="inline-flex min-h-9 items-center gap-1 rounded-full px-3 text-sm font-medium text-primary hover:bg-[color-mix(in_srgb,var(--primary)_12%,transparent)]" href={`/transactions?account=${encodeURIComponent(a.key)}&period=all&profile=all`}>
              Filter and total all {d.count} <Icon name="arrowRight" className="size-4" />
            </Link>
          </CardHead>
          {d.rows.length === 0 ? <Empty>No transactions on this account.</Empty> : (
            <>
              <TxList rows={d.rows} label={`Transactions on ${a.label}`} today={d.base.today} />
              <Pager page={d.page} pages={d.pages} href={(p) => hrefWith(path, sp, { page: String(p) })} />
            </>
          )}
        </Card>
      </div>
    </>
  );
}
