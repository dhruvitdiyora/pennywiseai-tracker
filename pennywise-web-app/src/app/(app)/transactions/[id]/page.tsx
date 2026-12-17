import Link from "next/link";
import { notFound } from "next/navigation";
import { ActivityList } from "@/components/ActivityList";
import { activityRows } from "@/components/activity-rows";
import { asOfText } from "@/components/AsOf";
import { Avatar } from "@/components/Avatar";
import { Icon, type IconName } from "@/components/icons";
import { Money } from "@/components/money";
import { PersonAvatar, rowLink } from "@/components/People";
import { NoData } from "@/components/states";
import { toneVars } from "@/components/tone";
import { TransactionEdit } from "@/components/TransactionEdit";
import { REIMBURSEMENT, typeIcon } from "@/components/TxList";
import { MoreLink, PageHeader, SectionHead } from "@/components/ui";
import { formatDayTime, formatTime, signOf, typeName } from "@/components/format";
import { getDb } from "@/server/db";
import { loadBase } from "@/server/queries/common";
import { peopleData } from "@/server/queries/people";
import { transactionDetail } from "@/server/queries/transactions";
import { splitOf } from "@/core/people";
import { amountsHidden } from "@/server/privacy";
import { activityList } from "@/server/sync/activity";
import { hasPairedDevice } from "@/server/sync/devices";
import { addOptions, findRow } from "@/server/sync/web";
import { requireUser } from "@/server/session";

export const metadata = { title: "Transaction · Kharcha Paani" };
const BACK = { href: "/transactions", label: "Transactions" };

const value = "inline-flex max-w-full min-h-8 items-center gap-2 rounded-[18px] px-3 py-1.5 text-left text-sm leading-5 font-semibold break-words";
/** One line of the receipt: its name, a dashed leader, and the value on a chip. */
function Line({ label, icon, href, className = "bg-chip", style, children }: { label: string; icon?: React.ReactNode; href?: string; className?: string; style?: React.CSSProperties; children: React.ReactNode }) {
  const chip = <>{icon}<span className="min-w-0 [overflow-wrap:anywhere]">{children}</span></>;
  return (
    <div className="flex min-h-11 items-center gap-3">
      <dt className="flex min-w-18 flex-1 items-center gap-3 text-xs tracking-wide whitespace-nowrap text-muted uppercase after:h-0 after:flex-1 after:border-t after:border-dashed after:border-outline/70">{label}</dt>
      <dd className="flex max-w-[72%] min-w-0 justify-end">
        {href ? <Link href={href} className={`press ${value} min-h-11 ${className}`}>{chip}<Icon name="chevronRight" className="-mr-1 size-4" /></Link> : <span className={`${value} ${className}`} style={style}>{chip}</span>}
      </dd>
    </div>
  );
}
const Glyph = ({ name }: { name: IconName }) => <Icon name={name} className="size-[18px] text-muted" />;

const WASH: Record<string, string> = { INCOME: "income", EXPENSE: "expense", CREDIT: "credit", TRANSFER: "transfer", INVESTMENT: "investment" };

export default async function TransactionPage({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireUser();
  const { id } = await params;
  const hidden = await amountsHidden();
  const db = await getDb();
  // A row made on the site that no phone has numbered yet has a negative id (sync/projection.ts, webIdOf).
  const syncOn = await hasPairedDevice(db, user.id);
  const d = /^-?\d{1,16}$/.test(id) ? await transactionDetail(db, user.id, Number(id)) : null;
  if (!d) {
    if (!(await loadBase(db, user.id))) return (<><PageHeader title="Transaction" back={BACK} /><NoData /></>);
    notFound();
  }
  const t = d.tx;
  const { categories } = await addOptions(db, user.id);
  const name = d.merchantAlias ?? t.merchantName;
  const note = t.excludedFromAnalytics ? "excluded from analytics" : t.loanId != null ? "part of a loan" : t.lentSharesTotal != null ? "shares lent to others"
    : t.refundedTotal != null ? "money back taken off" : t.refundLinkedTotal != null ? "paid purchases back" : null;
  const people = await peopleData(db, user.id);
  const split = people ? splitOf(people.data, t.sourceId) : null;
  // Its own entries in the activity log (a row from an import made before sync has none).
  const held = await findRow(db, user.id, "transactions", t.sourceId);
  const history = held ? (await activityList(db, user.id, { tbl: "transactions", syncId: held.syncId, limit: 20 })).entries : [];
  const side = d.splits.length > 0 || d.pair.length > 0 || split != null || history.length > 0;
  const kind = WASH[t.transactionType] ?? "neutral";
  const asOf = asOfText(d.base);
  return (
    <>
      <PageHeader title="Transaction details" back={BACK}>
        <TransactionEdit tx={{ id: t.sourceId, category: t.category, description: t.description, excludedFromAnalytics: t.excludedFromAnalytics }}
          categories={categories.map((c) => c.name)} />
      </PageHeader>

      <div className="grid grid-cols-1 items-start gap-x-6 gap-y-5 xl:grid-cols-12">
        <div className="xl:col-span-7">
          <section aria-label={name} className="receipt mx-auto max-w-xl xl:mx-0">
            <div className="flex items-center gap-2 pt-6 pb-4 before:h-0 before:flex-1 before:border-t before:border-dashed before:border-outline/70 after:h-0 after:flex-1 after:border-t after:border-dashed after:border-outline/70">
              <h2 className="flex max-w-[84%] min-w-0 items-center gap-3 rounded-full border border-outline py-2 pr-5 pl-2 text-base font-semibold">
                <Avatar avatar={d.avatar} size={36} /><span className="min-w-0 [overflow-wrap:anywhere]">{name}</span>
              </h2>
            </div>
            <dl className="space-y-0.5 px-4 pb-5">
              <Line label="Date" icon={<Glyph name="calendar" />}>{formatDayTime(t.dateTime).replace(/,? (at )?\d\d:\d\d$/, "")} · {formatTime(t.dateTime)}</Line>
              <Line label="Type" icon={<Icon name={typeIcon(t.transactionType)} className="size-[18px]" />} className={`text-${kind}`} style={{ background: `color-mix(in srgb, var(--${kind}) 20%, var(--card))` }}>{typeName(t.transactionType)}</Line>
              <Line label="Category" icon={<Avatar avatar={d.category.avatar} size={22} />} className="tone bg-[color-mix(in_srgb,var(--t)_20%,transparent)]" style={toneVars(d.category.tone)}>{t.category}</Line>
              {d.account ? <Line label="Account" icon={<Glyph name="bank" />} href={`/accounts/${encodeURIComponent(d.account.key)}`}>{d.account.label}</Line> : <Line label="Account" icon={<Glyph name="bank" />}>None</Line>}
              {t.transactionType === "TRANSFER" && (t.fromAccount || t.toAccount) && (
                <Line label="Transfer" icon={<Glyph name="transfer" />}>{[t.fromBankName, t.fromAccount].filter(Boolean).join(" ") || "?"} to {[t.toBankName, t.toAccount].filter(Boolean).join(" ") || "?"}</Line>
              )}
              {d.profile && <Line label="Profile" icon={<Glyph name="person" />}>{d.profile}</Line>}
              {d.group && <Line label="Group" icon={<Glyph name="folder" />}>{d.group.name}{d.group.note ? ` · ${d.group.note}` : ""}</Line>}
              {d.tags.length > 0 && <Line label="Tags" icon={<Glyph name="tag" />}>{d.tags.join(", ")}</Line>}
              {t.isRecurring && <Line label="Recurring" icon={<Glyph name="repeat" />}>Yes</Line>}
              {t.reimbursementStatus && REIMBURSEMENT[t.reimbursementStatus] && (
                <Line label="Reimbursement" className="bg-[color-mix(in_srgb,var(--loan)_20%,transparent)] text-loan">{REIMBURSEMENT[t.reimbursementStatus]}</Line>
              )}
              {d.merchantAlias && <Line label="Received as">{t.merchantName}</Line>}
              {t.reference && <Line label="Reference">{t.reference}</Line>}
              {t.description && <Line label="Note" icon={<Glyph name="note" />}>{t.description}</Line>}
              {t.refundedTotal != null && <Line label="Money back"><Money amount={t.refundedTotal} currency={t.currency} tone="INCOME" /> came back for this: it counts net, in its own month</Line>}
              {t.refundLinkedTotal != null && <Line label="Money back"><Money amount={t.refundLinkedTotal} currency={t.currency} /> of this paid purchases back, so it isn&apos;t counted as income</Line>}
              {t.budgetImpactType === "DEDUCT_SPENT" && <Line label="Budget">A refund: it lowers spending{t.budgetCategory ? ` in ${t.budgetCategory}` : ""}</Line>}
              {t.budgetImpactType === "ADD_TO_LIMIT" && <Line label="Budget">Extra budget{t.budgetCategory ? ` for ${t.budgetCategory}` : ""}</Line>}
            </dl>
            <div className="tear" />
            <div className="px-4 pt-6 pb-7 text-center">
              <p className="text-sm font-medium text-muted">Amount</p>
              <p className="text-4xl leading-12 font-bold"><Money amount={t.amount} currency={t.currency} tone={t.transactionType} sign={signOf(t.transactionType)} fit={15} /></p>
              {d.counted != null && (
                <p className="text-sm text-muted">
                  {d.counted === "0" ? "Not counted in totals" : <>Counted in totals: <Money amount={d.counted} currency={t.currency} className="font-semibold text-text" /></>}{note && ` · ${note}`}
                </p>
              )}
            </div>
          </section>
          {t.sourceId < 0 && syncOn && <p className="mt-3 max-w-xl text-center text-sm text-muted">Added on this site, not on your phone yet</p>}
          {asOf && <p className="mt-3 max-w-xl text-center text-xs text-muted max-xl:mx-auto">{asOf}</p>}
        </div>

        {side && (
          <div className="space-y-4 xl:col-span-5">
            {split && (
              <section>
                <SectionHead title="Split with">{split.group && <MoreLink href={`/people/groups/${split.group.id}`}>{split.group.name}</MoreLink>}</SectionHead>
                <ul className="rows">
                  {split.paidBy && (
                    <li>
                      <Link href={`/people/${encodeURIComponent(split.paidBy.key)}`} className={rowLink}>
                        <PersonAvatar name={split.paidBy.name} size={40} />
                        <span className="min-w-0 flex-1"><span className="block truncate font-medium">Paid by {split.paidBy.name}</span><span className="block text-sm text-muted">The whole bill <Money amount={split.paidBy.billTotal} currency={t.currency} />{split.paidBy.settled ? " · settled" : ""}</span></span>
                        <span className="shrink-0 text-right"><Money amount={split.paidBy.amount} currency={t.currency} className="font-semibold text-credit" /><span className="block text-xs text-muted">You owe</span></span>
                      </Link>
                    </li>
                  )}
                  {split.shares.map((x) => (
                    <li key={x.key}>
                      <Link href={`/people/${encodeURIComponent(x.key)}`} className={rowLink}>
                        <PersonAvatar name={x.name} size={40} />
                        <span className="min-w-0 flex-1"><span className="block truncate font-medium">{x.name}</span>{x.settled && <span className="block text-sm text-muted">Settled</span>}</span>
                        <span className="shrink-0 text-right"><Money amount={x.amount} currency={t.currency} tone="INCOME" className="font-semibold" /><span className="block text-xs text-muted">Owes you</span></span>
                      </Link>
                    </li>
                  ))}
                </ul>
                {split.shares.length > 0 && <p className="mt-2 px-4 text-sm text-muted">Only your part counts as spending.</p>}
              </section>
            )}
            {d.splits.length > 0 && (
              <section>
                <SectionHead title="Category splits" />
                <ul className="rows">
                  {d.splits.map((s) => (
                    <li key={s.id} className="flex min-h-14 items-center justify-between gap-3 px-4 py-2">
                      <span className="min-w-0 truncate font-medium">{s.category}</span>
                      <span className="shrink-0 text-right">
                        <Money amount={s.amount} currency={t.currency} className="font-semibold" />
                        {s.counted != null && <span className="block text-xs text-muted">counted <Money amount={s.counted} currency={t.currency} /></span>}
                      </span>
                    </li>
                  ))}
                </ul>
              </section>
            )}
            {history.length > 0 && (
              <section>
                <SectionHead title="History"><MoreLink href="/settings/activity">All activity</MoreLink></SectionHead>
                <ActivityList rows={activityRows(history, hidden).map((r) => ({ ...r, href: null }))} label="History" />
              </section>
            )}
            {d.pair.length > 0 && (
              <section>
                <SectionHead title="Other side of this transfer" />
                <ul className="rows">
                  {d.pair.map((p) => (
                    <li key={p.id}>
                      <Link href={`/transactions/${p.id}`} className={`${rowLink} px-4`}>
                        <span className="min-w-0 flex-1"><span className="block truncate font-medium">{p.merchant}</span><span className="block text-sm text-muted">{formatDayTime(p.dateTime)}{p.account ? ` · ${p.account}` : ""}</span></span>
                        <Money amount={p.amount} currency={p.currency} tone="TRANSFER" className="shrink-0 font-semibold" />
                      </Link>
                    </li>
                  ))}
                </ul>
              </section>
            )}
          </div>
        )}
      </div>
    </>
  );
}
