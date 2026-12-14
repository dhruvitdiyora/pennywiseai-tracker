import Link from "next/link";
import { notFound } from "next/navigation";
import { asOfText } from "@/components/AsOf";
import { Avatar } from "@/components/Avatar";
import { Money } from "@/components/money";
import { PersonAvatar } from "@/components/People";
import { NoData } from "@/components/states";
import { TransactionEdit } from "@/components/TransactionEdit";
import { BackLink, Card, CardHead, PageHeader, Pill } from "@/components/ui";
import { formatDayTime, signOf, typeName } from "@/components/format";
import { getDb } from "@/server/db";
import { loadBase } from "@/server/queries/common";
import { peopleData } from "@/server/queries/people";
import { transactionDetail } from "@/server/queries/transactions";
import { splitOf } from "@/core/people";
import { amountsHidden } from "@/server/privacy";
import { hasPairedDevice } from "@/server/sync/devices";
import { addOptions } from "@/server/sync/web";
import { requireUser } from "@/server/session";

export const metadata = { title: "Transaction · Kharcha Paani" };

function Row({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="flex flex-col gap-0.5 border-t border-line/60 py-3 first:border-t-0 first:pt-0 last:pb-0 sm:flex-row sm:justify-between sm:gap-4">
      <dt className="text-sm text-muted">{label}</dt>
      <dd className="min-w-0 font-medium break-words sm:text-right">{children}</dd>
    </div>
  );
}

const rowLink = "-mx-2 flex min-h-14 items-center justify-between gap-3 rounded-2xl px-2 py-2 transition-colors hover:bg-[color-mix(in_srgb,var(--text)_6%,transparent)]";

export default async function TransactionPage({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireUser();
  const { id } = await params;
  await amountsHidden();
  const db = await getDb();
  // A row made on the site that no phone has numbered yet has a negative id (sync/projection.ts, webIdOf).
  const syncOn = await hasPairedDevice(db, user.id);
  const d = /^-?\d{1,16}$/.test(id) ? await transactionDetail(db, user.id, Number(id)) : null;
  if (!d) {
    if (!(await loadBase(db, user.id))) return (<><PageHeader title="Transaction" /><NoData /></>);
    notFound();
  }
  const t = d.tx;
  const { categories } = await addOptions(db, user.id);
  const name = d.merchantAlias ?? t.merchantName;
  const note = t.excludedFromAnalytics ? "excluded from analytics" : t.loanId != null ? "part of a loan" : t.lentSharesTotal != null ? "shares lent to others"
    : t.refundedTotal != null ? "money back taken off" : t.refundLinkedTotal != null ? "paid purchases back" : null;
  const people = await peopleData(db, user.id);
  const split = people ? splitOf(people.data, t.sourceId) : null;
  const side = d.splits.length > 0 || d.pair.length > 0 || split != null;
  return (
    <>
      <BackLink href="/transactions">Transactions</BackLink>
      <PageHeader title={name} sub={asOfText(d.base.backupCreated)}>
        <TransactionEdit tx={{ id: t.sourceId, category: t.category, description: t.description, excludedFromAnalytics: t.excludedFromAnalytics }}
          categories={categories.map((c) => c.name)} />
      </PageHeader>

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-12">
        <div className={`space-y-4 ${side ? "xl:col-span-7" : "max-w-3xl xl:col-span-12"}`}>
          <Card>
            <div className="flex items-center gap-4">
              <Avatar avatar={d.avatar} size={56} />
              <div className="min-w-0">
                <p className="text-sm text-muted">{typeName(t.transactionType)} · {formatDayTime(t.dateTime)}</p>
                <p className="text-4xl font-bold tracking-tight"><Money amount={t.amount} currency={t.currency} tone={t.transactionType} sign={signOf(t.transactionType)} /></p>
              </div>
            </div>
            {d.counted != null && (
              <div className="mt-4 flex flex-wrap items-center gap-2 text-sm text-muted">
                <span>{d.counted === "0" ? "Not counted in totals" : <>Counted in totals: <Money amount={d.counted} currency={t.currency} className="font-semibold text-text" /></>}</span>
                {note && <Pill>{note}</Pill>}
              </div>
            )}
            {t.sourceId < 0 && syncOn && <p className="mt-3"><Pill>Added on this site · not on your phone yet</Pill></p>}
          </Card>

          <Card>
            <dl>
              <Row label="Category">{t.category}</Row>
              <Row label="Account">{d.account ? <Link className="text-primary hover:underline" href={`/accounts/${encodeURIComponent(d.account.key)}`}>{d.account.label}</Link> : "None"}</Row>
              {d.merchantAlias && <Row label="Merchant (as received)">{t.merchantName}</Row>}
              {d.profile && <Row label="Profile">{d.profile}</Row>}
              {d.tags.length > 0 && <Row label="Tags"><span className="inline-flex flex-wrap justify-end gap-1">{d.tags.map((x) => <Pill key={x}>{x}</Pill>)}</span></Row>}
              {d.group && <Row label="Group">{d.group.name}{d.group.note ? ` · ${d.group.note}` : ""}</Row>}
              {t.description && <Row label="Description">{t.description}</Row>}
              {t.reference && <Row label="Reference">{t.reference}</Row>}
              {t.isRecurring && <Row label="Recurring">Yes</Row>}
              {t.refundedTotal != null && <Row label="Money back"><Money amount={t.refundedTotal} currency={t.currency} tone="INCOME" /> came back for this: it counts net, in its own month</Row>}
              {t.refundLinkedTotal != null && <Row label="Money back"><Money amount={t.refundLinkedTotal} currency={t.currency} /> of this paid purchases back, so it isn&apos;t counted as income</Row>}
              {t.budgetImpactType === "DEDUCT_SPENT" && <Row label="Budget">A refund: it lowers spending{t.budgetCategory ? ` in ${t.budgetCategory}` : ""}</Row>}
              {t.budgetImpactType === "ADD_TO_LIMIT" && <Row label="Budget">Extra budget{t.budgetCategory ? ` for ${t.budgetCategory}` : ""}</Row>}
              {t.transactionType === "TRANSFER" && (t.fromAccount || t.toAccount) && (
                <Row label="Transfer">{[t.fromBankName, t.fromAccount].filter(Boolean).join(" ") || "?"} → {[t.toBankName, t.toAccount].filter(Boolean).join(" ") || "?"}</Row>
              )}
            </dl>
          </Card>
        </div>

        {side && (
          <div className="space-y-4 xl:col-span-5">
            {split && (
              <Card>
                <CardHead title="Split">
                  {split.group && <Link href={`/people/groups/${split.group.id}`} className="text-sm font-medium text-primary hover:underline">{split.group.name}</Link>}
                </CardHead>
                <ul>
                  {split.paidBy && (
                    <li>
                      <Link href={`/people/${encodeURIComponent(split.paidBy.key)}`} className={rowLink}>
                        <span className="flex min-w-0 items-center gap-3"><PersonAvatar name={split.paidBy.name} size={32} /><span className="min-w-0 truncate font-medium">Paid by {split.paidBy.name}<span className="block text-sm font-normal text-muted">the whole bill <Money amount={split.paidBy.billTotal} currency={t.currency} />{split.paidBy.settled ? " · settled" : ""}</span></span></span>
                        <span className="text-right text-sm">You owe <Money amount={split.paidBy.amount} currency={t.currency} className="font-semibold text-credit" /></span>
                      </Link>
                    </li>
                  )}
                  {split.shares.map((x) => (
                    <li key={x.key}>
                      <Link href={`/people/${encodeURIComponent(x.key)}`} className={rowLink}>
                        <span className="flex min-w-0 items-center gap-3"><PersonAvatar name={x.name} size={32} /><span className="min-w-0 truncate font-medium">{x.name}{x.settled && <span className="block text-sm font-normal text-muted">settled</span>}</span></span>
                        <span className="text-right text-sm">Owes you <Money amount={x.amount} currency={t.currency} tone="INCOME" className="font-semibold" /></span>
                      </Link>
                    </li>
                  ))}
                </ul>
                {split.shares.length > 0 && <p className="mt-2 text-sm text-muted">Only your part counts as spending.</p>}
              </Card>
            )}
            {d.splits.length > 0 && (
              <Card>
                <CardHead title="Category splits" />
                <ul>
                  {d.splits.map((s) => (
                    <li key={s.id} className="flex min-h-12 items-center justify-between gap-3 border-t border-line/60 py-2 first:border-t-0">
                      <span className="min-w-0 truncate">{s.category}</span>
                      <span className="text-right">
                        <Money amount={s.amount} currency={t.currency} className="font-semibold" />
                        {s.counted != null && <span className="block text-xs text-muted">counted <Money amount={s.counted} currency={t.currency} /></span>}
                      </span>
                    </li>
                  ))}
                </ul>
              </Card>
            )}
            {d.pair.length > 0 && (
              <Card>
                <CardHead title="Other side of this transfer" />
                <ul>
                  {d.pair.map((p) => (
                    <li key={p.id}>
                      <Link href={`/transactions/${p.id}`} className={rowLink}>
                        <span className="min-w-0 truncate font-medium">{p.merchant}<span className="block text-sm font-normal text-muted">{formatDayTime(p.dateTime)}{p.account ? ` · ${p.account}` : ""}</span></span>
                        <Money amount={p.amount} currency={p.currency} tone="TRANSFER" className="font-semibold" />
                      </Link>
                    </li>
                  ))}
                </ul>
              </Card>
            )}
          </div>
        )}
      </div>
    </>
  );
}
