import Link from "next/link";
import { asOfText, subline } from "@/components/AsOf";
import { Chips } from "@/components/Chips";
import { Icon } from "@/components/icons";
import { Money } from "@/components/money";
import { MoreMenu } from "@/components/MoreMenu";
import { NoData, Empty } from "@/components/states";
import { Pager, TxList } from "@/components/TxList";
import { Card, PageHeader, RoundLink, Tile, buttonClass } from "@/components/ui";
import { TYPE_LABELS, formatDay, formatShortDay, hrefWith } from "@/components/format";
import { TYPE_FILTERS } from "@/core/analytics";
import { getDb } from "@/server/db";
import { TX_PERIODS, type TxPeriod, transactionList } from "@/server/queries/transactions";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";

export const metadata = { title: "Transactions · Kharcha Paani" };

type Totals = NonNullable<Awaited<ReturnType<typeof transactionList>>>["totals"];

/** One currency's totals for the filtered list, as the app's joined block (TransactionTotalsCard.kt). */
function CurrencyTotals({ t, named }: { t: NonNullable<ReturnType<Totals["byCurrency"]["get"]>>; named: boolean }) {
  const c = t.currency;
  const loss = t.net.isNegative();
  return (
    <section aria-label={`${c} totals`}>
      {named && <h2 className="px-4 pb-2 text-sm font-semibold">{c} <span className="font-normal text-muted">{t.transactionCount.toLocaleString("en-IN")} counted</span></h2>}
      <dl className="totals">
        <Tile icon="income" label="Income" tone="text-income"><Money amount={t.income} currency={c} tone="INCOME" fit={15} /></Tile>
        <Tile icon="expense" label="Expenses" tone="text-expense"><Money amount={t.expenses} currency={c} tone="EXPENSE" fit={15} /></Tile>
        {!t.credit.isZero() && <Tile icon="card" label="Card spend" tone="text-credit"><Money amount={t.credit} currency={c} tone="CREDIT" fit={15} /></Tile>}
        {!t.transfer.isZero() && <Tile icon="transfer" label="Transfers" tone="text-transfer"><Money amount={t.transfer} currency={c} tone="TRANSFER" fit={15} /></Tile>}
        {!t.investment.isZero() && <Tile icon="invest" label="Investments" tone="text-investment"><Money amount={t.investment} currency={c} tone="INVESTMENT" fit={15} /></Tile>}
        <Tile icon="net" label="Net" tone={loss ? "text-expense" : "text-income"}><Money amount={t.net} currency={c} tone={loss ? "EXPENSE" : "INCOME"} sign={t.net.gt(0) ? "+" : ""} fit={15} /></Tile>
      </dl>
    </section>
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
    <label className="field">
      <span className="label">{label}</span>
      <select name={name} defaultValue={value}>{options.map(([v, l]) => <option key={v} value={v}>{l}</option>)}</select>
    </label>
  );
  const windowText = f.from && f.to ? `${formatShortDay(f.from)} – ${formatDay(f.to)}`
    : f.from ? `From ${formatDay(f.from)}` : f.to ? `Until ${formatDay(f.to)}` : "All time";
  const periods = (Object.keys(TX_PERIODS) as TxPeriod[]).filter((p) => p !== "custom" || custom);
  const count = `${view.count.toLocaleString("en-IN")} ${view.count === 1 ? "transaction" : "transactions"}`;
  const href = (changes: Record<string, string | null>) => hrefWith("/transactions", sp, { ...changes, page: null });
  // What is narrowing the list, each with its own way off, as the app's row of set filters.
  const set: [string, string][] = [
    ...(custom ? [["from", windowText] as [string, string]] : []),
    ...(f.category ? [["category", f.category] as [string, string]] : []),
    ...(f.account ? [["account", view.options.accounts.find((a) => a.key === f.account)?.label ?? f.account] as [string, string]] : []),
    ...(f.currency ? [["currency", f.currency] as [string, string]] : []),
    ...(f.tag ? [["tag", f.tag] as [string, string]] : []),
    ...(explicitProfile ? [["profile", view.options.profiles.find((p) => p.id === f.profile)?.name ?? "Profile"] as [string, string]] : []),
  ];
  // The person's own currency first, the rest behind it, as the app's currency pill.
  const own = view.base.settings.baseCurrency;
  const currencies = [...view.totals.currencies].sort((a, b) => Number(b === own) - Number(a === own));
  return (
    <>
      <PageHeader title="Transactions" sub={subline(count, asOfText(view.base))}>
        <span className="lg:hidden"><RoundLink href="/transactions/new" label="Add transaction" icon="plus" /></span>
        <MoreMenu places={[
          { href: exportHref, title: "Export CSV", sub: "Every transaction these filters show", icon: "download", hue: "green", download: true },
          { href: "/transactions/trash", title: "Trash", sub: "Restore what was deleted", icon: "trash", hue: "red" },
          { href: "/settings/activity", title: "Activity", sub: "What changed, with Undo", icon: "clock", hue: "blue" },
        ]} />
      </PageHeader>

      <div className="grid grid-cols-1 items-start gap-x-6 xl:grid-cols-12">
        <div className="min-w-0 xl:sticky xl:top-16 xl:col-span-5">
          <form method="get" role="search" aria-label="Filter transactions">
            <input type="hidden" name="type" value={f.type} />
            {!custom && <input type="hidden" name="period" value={f.period} />}
            <div className="relative">
              <span className="pointer-events-none absolute inset-y-0 left-4 grid place-items-center text-muted"><Icon name="search" className="size-6" /></span>
              <input type="search" name="q" defaultValue={f.q} placeholder="Search transactions…" aria-label="Search by merchant, tag or amount" enterKeyHint="search"
                className="block min-h-14 w-full min-w-0 appearance-none rounded-full bg-card pr-15 pl-13 text-base outline-offset-0 placeholder:text-muted" />
              <button aria-label="Search" className="press absolute top-1.5 right-1.5 grid size-11 place-items-center rounded-full bg-fill"><Icon name="chevronRight" className="size-6" /></button>
            </div>

            <div className="my-2 space-y-0.5">
              <Chips label="Period" items={periods.map((p) => ({
                href: p === "custom" ? href({}) : href({ period: p === "cycle" ? null : p, from: null, to: null }),
                text: p === "custom" ? windowText : TX_PERIODS[p], current: f.period === p,
              }))} />
              <Chips label="Type" items={TYPE_FILTERS.map((t) => ({ href: href({ type: t }), text: TYPE_LABELS[t]!.replace(" (expense and card)", ""), current: f.type === t }))} />
            </div>

            <details className="fold group">
              <summary className={`tap flex min-h-13 items-center gap-3 rounded-full px-4 font-medium ${active > 0 ? "bg-fill" : "bg-card"}`}>
                <Icon name="filter" className="size-6" />More filters{active > 0 && ` (${active} active)`}
                <Icon name="chevron" className="ml-auto size-6 transition-transform group-open:rotate-180" />
              </summary>
              <div className="pt-2">
                <div className="rows grid-cols-2! *:rounded-lg!">
                  <label className="field"><span className="label">From</span><input type="date" name="from" defaultValue={custom ? f.from ?? "" : ""} /></label>
                  <label className="field"><span className="label">To</span><input type="date" name="to" defaultValue={custom ? f.to ?? "" : ""} /></label>
                  {select("category", "Category", f.category ?? "", [["", "All categories"], ...view.options.categories.map((c): [string, string] => [c, c])])}
                  {select("account", "Account", f.account ?? "", [["", "All accounts"], ...view.options.accounts.map((a): [string, string] => [a.key, a.label])])}
                  {select("currency", "Currency", f.currency ?? "", [["", "All currencies"], ...[...new Set([...view.options.currencies, ...(f.currency ? [f.currency] : [])])].map((c): [string, string] => [c, c])])}
                  {view.options.tags.length > 0 && select("tag", "Tag", f.tag ?? "", [["", "All tags"], ...view.options.tags.map((t): [string, string] => [t, t])])}
                  {view.options.profiles.length > 1 && select("profile", "Profile", profile, [["all", "All profiles"], ...view.options.profiles.map((p): [string, string] => [String(p.id), p.name])])}
                </div>
                <div className="mt-3 flex justify-end gap-2">
                  <Link href="/transactions" className={buttonClass("text")}>Reset</Link>
                  <button className={buttonClass()}>Apply</button>
                </div>
              </div>
            </details>
          </form>

          {set.length > 0 && (
            <div className="mt-1 flex flex-wrap gap-x-2">
              {set.map(([key, text]) => (
                <Link key={key} href={href(key === "from" ? { from: null, to: null } : { [key]: null })} scroll={false} aria-label={`Remove filter: ${text}`} className="inline-flex min-h-11 max-w-full items-center">
                  <span className="press inline-flex min-h-9 max-w-full items-center gap-2 rounded-[14px] bg-fill pr-2.5 pl-4 text-sm font-semibold"><span className="truncate">{text}</span><Icon name="close" className="size-4" /></span>
                </Link>
              ))}
            </div>
          )}

          {view.rows.length > 0 && <section aria-label={`Totals, ${windowText}`} className="mt-4">
            {currencies.length === 0 ? <Card className="text-sm text-muted">Nothing counted in {windowText === "All time" ? "any period" : windowText}.</Card> : (
              <>
                <CurrencyTotals t={view.totals.byCurrency.get(currencies[0]!)!} named={currencies.length > 1} />
                {currencies.length > 1 && (
                  <details className="fold group mt-2">
                    <summary className="tap mx-auto flex min-h-11 w-fit items-center gap-1 rounded-full bg-fill pr-2.5 pl-4 text-sm font-semibold">{currencies.slice(1).join(", ")}<Icon name="chevron" className="transition-transform group-open:rotate-180" /></summary>
                    <div className="space-y-3 pt-2">{currencies.slice(1).map((c) => <CurrencyTotals key={c} t={view.totals.byCurrency.get(c)!} named />)}</div>
                  </details>
                )}
                <p className="mt-2 px-4 text-xs text-muted">{windowText}. {currencies.length > 1 && "Each currency on its own. "}Loans, lent shares and excluded rows are listed but not counted.</p>
              </>
            )}
          </section>}
        </div>

        <div className="min-w-0 max-xl:mt-1 xl:col-span-7">
          {view.rows.length === 0 ? (
            <div className="mt-4 xl:mt-0"><Empty>No transactions match these filters.<br /><Link href="/transactions" className={`${buttonClass("plain")} mt-4`}>Clear filters</Link></Empty></div>
          ) : (
            <>
              <TxList rows={view.rows} label="Transactions" today={view.base.today} days={view.days} />
              <Pager page={f.page} pages={view.pages} href={(p) => hrefWith("/transactions", sp, { page: String(p) })} />
            </>
          )}
        </div>
      </div>
    </>
  );
}
