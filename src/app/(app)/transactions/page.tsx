import Link from "next/link";
import { AsOf } from "@/components/AsOf";
import { Money } from "@/components/money";
import { NoData, Empty } from "@/components/states";
import { Pager, TxList } from "@/components/TxList";
import { Card, Title } from "@/components/ui";
import { TYPE_LABELS, hrefWith } from "@/components/format";
import { TYPE_FILTERS } from "@/core/analytics";
import { getDb } from "@/server/db";
import { transactionList } from "@/server/queries/transactions";
import { amountsHidden } from "@/server/privacy";
import { requireOwner } from "@/server/session";

export const metadata = { title: "Transactions · PennyWise" };

const field = "mt-1 block min-h-11 w-full min-w-0 rounded-2xl border border-line bg-high px-3 text-text";

export default async function TransactionsPage({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  await requireOwner();
  const sp = await searchParams;
  await amountsHidden();
  const view = await transactionList(await getDb(), sp);
  if (!view) return (<><Title>Transactions</Title><NoData /></>);
  const f = view.filters;
  const explicitProfile = typeof sp.profile === "string" && sp.profile !== "all";
  const active = [f.from, f.to, f.type !== "ALL", f.category, f.account, f.currency, f.tag, explicitProfile].filter(Boolean).length;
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
  return (
    <>
      <Title>Transactions</Title>
      <AsOf created={view.base.backupCreated} />

      <Card className="mb-4">
        <form method="get" role="search" aria-label="Filter transactions" className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
          <label className="block min-w-0 text-sm text-muted sm:col-span-2 lg:col-span-3">
            Search
            <input type="search" name="q" defaultValue={f.q} placeholder="Merchant, note, tag or amount" className={field} />
          </label>
          <details open={active > 0} className="group sm:col-span-2 lg:col-span-3">
            <summary className="inline-flex min-h-11 cursor-pointer items-center gap-2 rounded-full bg-high px-4 text-sm font-medium">
              More filters{active > 0 && ` (${active})`}
            </summary>
            <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
              <label className="block min-w-0 text-sm text-muted">From<input type="date" name="from" defaultValue={f.from ?? ""} className={field} /></label>
              <label className="block min-w-0 text-sm text-muted">To<input type="date" name="to" defaultValue={f.to ?? ""} className={field} /></label>
              {select("type", "Type", f.type, TYPE_FILTERS.map((t) => [t, TYPE_LABELS[t]!]))}
              {select("category", "Category", f.category ?? "", [["", "All categories"], ...view.options.categories.map((c): [string, string] => [c, c])])}
              {select("account", "Account", f.account ?? "", [["", "All accounts"], ...view.options.accounts.map((a): [string, string] => [a.key, a.label])])}
              {select("currency", "Currency", f.currency ?? "", [["", "All currencies"], ...[...new Set([...view.options.currencies, ...(f.currency ? [f.currency] : [])])].map((c): [string, string] => [c, c])])}
              {view.options.tags.length > 0 && select("tag", "Tag", f.tag ?? "", [["", "All tags"], ...view.options.tags.map((t): [string, string] => [t, t])])}
              {view.options.profiles.length > 1 && select("profile", "Profile", profile, [["all", "All profiles"], ...view.options.profiles.map((p): [string, string] => [String(p.id), p.name])])}
            </div>
          </details>
          <div className="flex flex-wrap items-end gap-3 sm:col-span-2 lg:col-span-3">
            <button className="min-h-11 cursor-pointer rounded-full bg-primary px-5 font-medium text-on-primary">Apply</button>
            <Link href="/transactions" className="inline-flex min-h-11 items-center rounded-full bg-high px-5 font-medium">Clear</Link>
            <a href={exportHref} className="inline-flex min-h-11 items-center rounded-full bg-high px-5 font-medium" download>Export CSV</a>
          </div>
        </form>
      </Card>

      <Card className="mb-4">
        <h2 className="mb-1 text-lg font-semibold">Totals</h2>
        <p className="mb-3 text-sm text-muted">
          {view.count} {view.count === 1 ? "transaction" : "transactions"}. Each currency is totalled on its own.
          Loans, lent shares and excluded rows are listed but not counted.
        </p>
        {view.totals.currencies.length === 0 ? <p className="text-muted">Nothing counted.</p> : (
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            {view.totals.currencies.map((c) => {
              const t = view.totals.byCurrency.get(c)!;
              const line = (label: string, amount: typeof t.income, tone: string) => (
                <div className="flex justify-between gap-3"><dt className="text-muted">{label}</dt><dd><Money amount={amount} currency={c} tone={tone} /></dd></div>
              );
              return (
                <section key={c} aria-label={`${c} totals`} className="rounded-2xl bg-high p-4">
                  <h3 className="mb-2 font-semibold">{c} <span className="text-sm font-normal text-muted">· {t.transactionCount} counted</span></h3>
                  <dl className="space-y-1 text-sm">
                    {line("Income", t.income, "INCOME")}
                    {line("Expenses", t.expenses, "EXPENSE")}
                    {!t.credit.isZero() && line("Card spend", t.credit, "CREDIT")}
                    {!t.transfer.isZero() && line("Transfers", t.transfer, "TRANSFER")}
                    {!t.investment.isZero() && line("Investments", t.investment, "INVESTMENT")}
                    <div className="flex justify-between gap-3 border-t border-line pt-1 font-medium"><dt>Net</dt><dd><Money amount={t.net} currency={c} /></dd></div>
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
          <TxList rows={view.rows} label="Transactions" />
          <Pager page={f.page} pages={view.pages} href={(p) => hrefWith("/transactions", sp, { page: String(p) })} />
        </Card>
      )}
    </>
  );
}
