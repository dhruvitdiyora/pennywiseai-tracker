import Link from "next/link";
import { asOfText } from "@/components/AsOf";
import { Chips } from "@/components/Chips";
import { Icon } from "@/components/icons";
import { Money } from "@/components/money";
import { NoData, Empty } from "@/components/states";
import { Pager, TxList } from "@/components/TxList";
import { Card, PageHeader } from "@/components/ui";
import { TYPE_LABELS, formatDay, formatShortDay, hrefWith } from "@/components/format";
import { TYPE_FILTERS } from "@/core/analytics";
import type { Dec } from "@/core/decimal";
import { getDb } from "@/server/db";
import { TX_PERIODS, type TxPeriod, transactionList } from "@/server/queries/transactions";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";

export const metadata = { title: "Transactions · Kharcha Paani" };

const field = "mt-1 block min-h-11 w-full min-w-0 rounded-2xl border border-line bg-[color-mix(in_srgb,var(--card)_70%,transparent)] px-3 text-text";
const pill = "glass inline-flex min-h-11 items-center gap-2 rounded-full px-4 text-sm font-medium";

function Figure({ label, amount, currency, tone, strong = false }: { label: string; amount: Dec; currency: string; tone?: string; strong?: boolean }) {
  return (
    <div className={`min-w-0 rounded-2xl px-3 py-2.5 ${strong ? "bg-[color-mix(in_srgb,var(--primary)_14%,transparent)]" : "bg-[color-mix(in_srgb,var(--text)_5%,transparent)]"}`}>
      <dt className="text-xs text-muted">{label}</dt>
      <dd className={`truncate ${strong ? "text-lg font-bold" : "font-semibold"}`}><Money amount={amount} currency={currency} tone={tone} /></dd>
    </div>
  );
}

export default async function TransactionsPage({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const user = await requireUser();
  const sp = await searchParams;
  await amountsHidden();
  const view = await transactionList(await getDb(), user.id, sp);
  if (!view) return (<><PageHeader title="Transactions" /><NoData /></>);
  const f = view.filters;
  const explicitProfile = typeof sp.profile === "string" && sp.profile !== "all";
  const custom = f.period === "custom";
  const active = [custom && f.from, custom && f.to, f.category, f.account, f.currency, f.tag, explicitProfile].filter(Boolean).length;
  const profile = f.profile == null ? "all" : String(f.profile);
  const exportHref = hrefWith("/api/transactions.csv", sp, { profile });
  const select = (name: string, label: string, value: string, options: [string, string][]) => (
    <label className="block min-w-0 text-sm text-muted">
      {label}
      <select name={name} defaultValue={value} className={field}>
        {options.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
      </select>
    </label>
  );
  const windowText = f.from && f.to ? `${formatShortDay(f.from)} – ${formatDay(f.to)}`
    : f.from ? `From ${formatDay(f.from)}` : f.to ? `Until ${formatDay(f.to)}` : "All time";
  const periods = (Object.keys(TX_PERIODS) as TxPeriod[]).filter((p) => p !== "custom" || custom);
  const count = `${view.count.toLocaleString("en-IN")} ${view.count === 1 ? "transaction" : "transactions"}`;
  return (
    <>
      <PageHeader title="Transactions" sub={`${asOfText(view.base.backupCreated)} · ${count}`}>
        <Link href="/transactions/trash" className={pill}><Icon name="trash" className="size-4" />Trash</Link>
        <a href={exportHref} className={pill} download><Icon name="download" className="size-4" />Export CSV</a>
        <Link href="/transactions/new" className="inline-flex min-h-11 items-center gap-2 rounded-full bg-primary px-4 text-sm font-semibold text-on-primary"><Icon name="plus" className="size-4" />Add</Link>
      </PageHeader>

      <Card className="mb-4">
        <form method="get" role="search" aria-label="Filter transactions">
          <input type="hidden" name="type" value={f.type} />
          {!custom && <input type="hidden" name="period" value={f.period} />}
          <div className="flex gap-2">
            <label className="relative min-w-0 flex-1">
              <span className="sr-only">Search</span>
              <span className="pointer-events-none absolute inset-y-0 left-4 grid place-items-center text-muted"><Icon name="search" /></span>
              <input type="search" name="q" defaultValue={f.q} placeholder="Merchant, tag or amount"
                className="block min-h-12 w-full min-w-0 rounded-full border border-line bg-[color-mix(in_srgb,var(--card)_70%,transparent)] pr-4 pl-12 text-text" />
            </label>
            <button className="min-h-12 shrink-0 cursor-pointer rounded-full bg-primary px-4 font-semibold text-on-primary sm:px-6">Search</button>
          </div>

          <div className="mt-3 space-y-2">
            <Chips label="Period" items={periods.map((p) => ({
              href: p === "custom" ? hrefWith("/transactions", sp, { page: null })
                : hrefWith("/transactions", sp, { period: p === "cycle" ? null : p, from: null, to: null, page: null }),
              text: p === "custom" ? windowText : TX_PERIODS[p], current: f.period === p,
            }))} />
            <Chips label="Type" items={TYPE_FILTERS.map((t) => ({ href: hrefWith("/transactions", sp, { type: t, page: null }), text: TYPE_LABELS[t]!.replace(" (expense and card)", ""), current: f.type === t }))} />
          </div>

          <details open={active > 0} className="mt-3">
            <summary className="inline-flex min-h-10 cursor-pointer list-none items-center gap-2 rounded-full px-3 text-sm font-medium text-primary hover:bg-[color-mix(in_srgb,var(--primary)_12%,transparent)] [&::-webkit-details-marker]:hidden">
              <Icon name="filter" className="size-4" />More filters{active > 0 && ` (${active})`}
            </summary>
            <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
              <label className="block min-w-0 text-sm text-muted">From<input type="date" name="from" defaultValue={custom ? f.from ?? "" : ""} className={field} /></label>
              <label className="block min-w-0 text-sm text-muted">To<input type="date" name="to" defaultValue={custom ? f.to ?? "" : ""} className={field} /></label>
              {select("category", "Category", f.category ?? "", [["", "All categories"], ...view.options.categories.map((c): [string, string] => [c, c])])}
              {select("account", "Account", f.account ?? "", [["", "All accounts"], ...view.options.accounts.map((a): [string, string] => [a.key, a.label])])}
              {select("currency", "Currency", f.currency ?? "", [["", "All currencies"], ...[...new Set([...view.options.currencies, ...(f.currency ? [f.currency] : [])])].map((c): [string, string] => [c, c])])}
              {view.options.tags.length > 0 && select("tag", "Tag", f.tag ?? "", [["", "All tags"], ...view.options.tags.map((t): [string, string] => [t, t])])}
              {view.options.profiles.length > 1 && select("profile", "Profile", profile, [["all", "All profiles"], ...view.options.profiles.map((p): [string, string] => [String(p.id), p.name])])}
            </div>
            <div className="mt-3 flex flex-wrap gap-2">
              <button className="min-h-11 cursor-pointer rounded-full bg-primary px-5 font-semibold text-on-primary">Apply filters</button>
              <Link href="/transactions" className="inline-flex min-h-11 items-center rounded-full px-5 font-medium text-primary hover:bg-[color-mix(in_srgb,var(--primary)_12%,transparent)]">Clear all</Link>
            </div>
          </details>
        </form>
      </Card>

      <Card className="mb-4">
        <div className="mb-3 flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
          <h2 className="text-lg font-semibold">Totals <span className="text-sm font-normal text-muted">· {windowText}</span></h2>
          <p className="text-sm text-muted">Each currency on its own. Loans, lent shares and excluded rows are listed but not counted.</p>
        </div>
        {view.totals.currencies.length === 0 ? <p className="text-muted">Nothing counted.</p> : (
          <div className="space-y-4">
            {view.totals.currencies.map((c) => {
              const t = view.totals.byCurrency.get(c)!;
              return (
                <section key={c} aria-label={`${c} totals`}>
                  {view.totals.currencies.length > 1 && <h3 className="mb-2 text-sm font-semibold">{c} <span className="font-normal text-muted">· {t.transactionCount.toLocaleString("en-IN")} counted</span></h3>}
                  <dl className="grid grid-cols-2 gap-2 sm:grid-cols-[repeat(auto-fit,minmax(9.5rem,1fr))]">
                    <Figure label="Income" amount={t.income} currency={c} tone="INCOME" />
                    <Figure label="Expenses" amount={t.expenses} currency={c} tone="EXPENSE" />
                    {!t.credit.isZero() && <Figure label="Card spend" amount={t.credit} currency={c} tone="CREDIT" />}
                    {!t.transfer.isZero() && <Figure label="Transfers" amount={t.transfer} currency={c} tone="TRANSFER" />}
                    {!t.investment.isZero() && <Figure label="Investments" amount={t.investment} currency={c} tone="INVESTMENT" />}
                    <Figure label="Net" amount={t.net} currency={c} strong />
                  </dl>
                </section>
              );
            })}
          </div>
        )}
      </Card>

      {view.rows.length === 0 ? (
        <Empty>No transactions match these filters. <Link href="/transactions" className="text-primary underline">Clear them</Link>.</Empty>
      ) : (
        <Card>
          <TxList rows={view.rows} label="Transactions" today={view.base.today} />
          <Pager page={f.page} pages={view.pages} href={(p) => hrefWith("/transactions", sp, { page: String(p) })} />
        </Card>
      )}
    </>
  );
}
