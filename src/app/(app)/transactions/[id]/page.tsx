import Link from "next/link";
import { notFound } from "next/navigation";
import { AsOf } from "@/components/AsOf";
import { Money } from "@/components/money";
import { NoData } from "@/components/states";
import { Card, Title } from "@/components/ui";
import { formatDayTime, signOf, typeName } from "@/components/format";
import { getDb } from "@/server/db";
import { loadBase } from "@/server/queries/common";
import { transactionDetail } from "@/server/queries/transactions";
import { amountsHidden } from "@/server/privacy";
import { requireOwner } from "@/server/session";

export const metadata = { title: "Transaction · PennyWise" };

function Row({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="flex flex-col gap-0.5 border-t border-line py-3 first:border-t-0 sm:flex-row sm:justify-between sm:gap-4">
      <dt className="text-sm text-muted">{label}</dt>
      <dd className="min-w-0 break-words sm:text-right">{children}</dd>
    </div>
  );
}

export default async function TransactionPage({ params }: { params: Promise<{ id: string }> }) {
  await requireOwner();
  const { id } = await params;
  await amountsHidden();
  const db = await getDb();
  const d = /^\d{1,15}$/.test(id) ? await transactionDetail(db, Number(id)) : null;
  if (!d) {
    if (!(await loadBase(db))) return (<><Title>Transaction</Title><NoData /></>);
    notFound();
  }
  const t = d.tx;
  return (
    <>
      <p className="mb-2"><Link href="/transactions" className="text-sm text-primary">← Transactions</Link></p>
      <Title>{d.merchantAlias ?? t.merchantName}</Title>
      <AsOf created={d.base.backupCreated} />
      <Card className="mb-4">
        <p className="text-sm text-muted">{typeName(t.transactionType)}</p>
        <p className="text-4xl font-bold tracking-tight"><Money amount={t.amount} currency={t.currency} tone={t.transactionType} sign={signOf(t.transactionType)} /></p>
        {d.counted != null && (
          <p className="mt-2 text-sm text-muted">
            {d.counted === "0" ? "Not counted in totals" : <>Counted in totals: <Money amount={d.counted} currency={t.currency} /></>}
            {t.excludedFromAnalytics ? " (excluded from analytics)" : t.loanId != null ? " (part of a loan)" : t.lentSharesTotal != null ? " (shares lent to others)" : ""}
          </p>
        )}
      </Card>
      <Card className="mb-4">
        <dl>
          <Row label="Date">{formatDayTime(t.dateTime)}</Row>
          {d.merchantAlias && <Row label="Merchant (as received)">{t.merchantName}</Row>}
          <Row label="Category">{t.category}</Row>
          <Row label="Account">{d.account ? <Link className="text-primary underline" href={`/accounts/${encodeURIComponent(d.account.key)}`}>{d.account.label}</Link> : "None"}</Row>
          {d.profile && <Row label="Profile">{d.profile}</Row>}
          {d.tags.length > 0 && <Row label="Tags">{d.tags.join(", ")}</Row>}
          {d.group && <Row label="Group">{d.group.name}{d.group.note ? ` · ${d.group.note}` : ""}</Row>}
          {t.description && <Row label="Description">{t.description}</Row>}
          {t.reference && <Row label="Reference">{t.reference}</Row>}
          {t.isRecurring && <Row label="Recurring">Yes</Row>}
          {t.budgetImpactType === "DEDUCT_SPENT" && <Row label="Budget">A refund: it lowers spending{t.budgetCategory ? ` in ${t.budgetCategory}` : ""}</Row>}
          {t.budgetImpactType === "ADD_TO_LIMIT" && <Row label="Budget">Extra budget{t.budgetCategory ? ` for ${t.budgetCategory}` : ""}</Row>}
          {t.transactionType === "TRANSFER" && (t.fromAccount || t.toAccount) && (
            <Row label="Transfer">{[t.fromBankName, t.fromAccount].filter(Boolean).join(" ") || "?"} → {[t.toBankName, t.toAccount].filter(Boolean).join(" ") || "?"}</Row>
          )}
        </dl>
      </Card>
      {d.splits.length > 0 && (
        <Card className="mb-4">
          <h2 className="mb-2 text-lg font-semibold">Category splits</h2>
          <ul className="divide-y divide-line">
            {d.splits.map((s) => (
              <li key={s.id} className="flex justify-between gap-3 py-2">
                <span className="min-w-0 truncate">{s.category}</span>
                <span className="text-right">
                  <Money amount={s.amount} currency={t.currency} />
                  {s.counted != null && <span className="block text-xs text-muted">counted <Money amount={s.counted} currency={t.currency} /></span>}
                </span>
              </li>
            ))}
          </ul>
        </Card>
      )}
      {d.pair.length > 0 && (
        <Card>
          <h2 className="mb-2 text-lg font-semibold">Other side of this transfer</h2>
          <ul className="divide-y divide-line">
            {d.pair.map((p) => (
              <li key={p.id}>
                <Link href={`/transactions/${p.id}`} className="flex min-h-12 items-center justify-between gap-3 py-2 hover:bg-high">
                  <span className="min-w-0 truncate">{p.merchant}<span className="block text-sm text-muted">{formatDayTime(p.dateTime)}{p.account ? ` · ${p.account}` : ""}</span></span>
                  <Money amount={p.amount} currency={p.currency} tone="TRANSFER" />
                </Link>
              </li>
            ))}
          </ul>
        </Card>
      )}
    </>
  );
}
