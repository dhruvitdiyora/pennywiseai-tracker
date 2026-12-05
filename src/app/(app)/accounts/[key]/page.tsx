import Link from "next/link";
import { notFound } from "next/navigation";
import { AsOf } from "@/components/AsOf";
import { LineChart } from "@/components/charts";
import { Money, formatMoney } from "@/components/money";
import { NoData, Empty } from "@/components/states";
import { Pager, TxList } from "@/components/TxList";
import { Card, Title } from "@/components/ui";
import { formatDay, formatDayTime, hrefWith } from "@/components/format";
import { dec } from "@/core/decimal";
import { getDb } from "@/server/db";
import { accountDetail, typeLabel } from "@/server/queries/accounts";
import { loadBase } from "@/server/queries/common";
import { amountsHidden } from "@/server/privacy";
import { requireOwner } from "@/server/session";
import { decodeSegment } from "@/lib/params";

export const metadata = { title: "Account · PennyWise" };

export default async function AccountPage({ params, searchParams }: {
  params: Promise<{ key: string }>; searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  await requireOwner();
  const [{ key }, sp] = await Promise.all([params, searchParams]);
  const db = await getDb();
  const d = await accountDetail(db, decodeSegment(key), sp);
  if (!d) {
    if (!(await loadBase(db))) return (<><Title>Account</Title><NoData /></>);
    notFound();
  }
  const a = d.account;
  const hidden = await amountsHidden();
  const path = `/accounts/${encodeURIComponent(a.key)}`;
  return (
    <>
      <p className="mb-2"><Link href="/accounts" className="text-sm text-primary">← Accounts</Link></p>
      <Title>{a.label}</Title>
      <AsOf created={d.base.backupCreated} />
      <Card className="mb-4">
        <p className="text-sm text-muted">
          {typeLabel(a.type)}{a.label !== `${a.bankName} ••${a.last4}` && ` · ${a.bankName} ••${a.last4}`}
          {a.group && ` · ${a.group}`}{a.profile && ` · ${a.profile}`}
        </p>
        <p className="text-4xl font-bold tracking-tight"><Money amount={a.balance} currency={a.currency} /></p>
        <p className="mt-1 text-sm text-muted">
          {a.isCard ? "Outstanding" : a.isLoan ? "Owed" : "Balance"} as of {formatDayTime(a.updated)}
          {a.isCard && a.creditLimit && <> · limit <Money amount={a.creditLimit} currency={a.currency} /></>}
        </p>
        <p className="mt-2 flex flex-wrap gap-1 text-xs">
          {a.hidden && <span className="rounded-full bg-high px-2 py-0.5 text-muted">Hidden on the phone</span>}
          {a.archived && <span className="rounded-full bg-high px-2 py-0.5 text-muted">Archived</span>}
          {a.ignored && <span className="rounded-full bg-high px-2 py-0.5 text-muted">Not tracked</span>}
          {!d.countsInNetWorth && <span className="rounded-full bg-high px-2 py-0.5 text-muted">Not in net worth</span>}
        </p>
        {a.note && <p className="mt-3 whitespace-pre-line text-sm">{a.note}</p>}
      </Card>

      <Card className="mb-4">
        <h2 className="mb-3 text-lg font-semibold">Balance trend</h2>
        {d.history.length < 2 ? <p className="text-muted">Only one balance recorded so far.</p> : (
          <LineChart title={`${a.label}: balance over time`} color={a.isCard ? "var(--credit)" : a.isLoan ? "var(--loan)" : "var(--primary)"}
            head={["Date", "Balance"]}
            points={d.history.map((h) => ({ label: formatDay(h.at), value: Number(h.balance), text: formatMoney(hidden, dec(h.balance), a.currency) }))} />
        )}
      </Card>

      <Card>
        <h2 className="mb-1 text-lg font-semibold">Transactions</h2>
        <p className="mb-2 text-sm text-muted">{d.count} on this account · <Link className="text-primary underline" href={`/transactions?account=${encodeURIComponent(a.key)}&profile=all`}>filter and total them</Link></p>
        {d.rows.length === 0 ? <Empty>No transactions on this account.</Empty> : (
          <>
            <TxList rows={d.rows} label={`Transactions on ${a.label}`} />
            <Pager page={d.page} pages={d.pages} href={(p) => hrefWith(path, sp, { page: String(p) })} />
          </>
        )}
      </Card>
    </>
  );
}
