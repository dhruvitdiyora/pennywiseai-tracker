import Link from "next/link";
import { asOfText } from "@/components/AsOf";
import { Avatar } from "@/components/Avatar";
import { LineChart } from "@/components/plot";
import { Icon, type IconName } from "@/components/icons";
import { Menu } from "@/components/Menu";
import { Money, formatMoney } from "@/components/money";
import { InstallApp } from "@/components/InstallApp";
import { NoData } from "@/components/states";
import { AddAccount } from "@/components/AddAccount";
import { TxList } from "@/components/TxList";
import { Card, CardHead, PageHeader } from "@/components/ui";
import { formatMonth, formatShortDay, hrefWith } from "@/components/format";
import type { Dec } from "@/core/decimal";
import { getDb } from "@/server/db";
import { homeView } from "@/server/queries/home";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";

export const metadata = { title: "Home · Kharcha Paani" };

const RANGE_LABELS = { "6m": "6M", "1y": "1Y", all: "All" } as const;
const RANGE_NAMES = { "6m": "6 months", "1y": "1 year", all: "all time" } as const;
const KIND_LABELS = { ASSETS: "Account", CARDS: "Credit card", LOANS: "Loan" } as const;

const more = "inline-flex min-h-9 items-center gap-1 rounded-full px-3 text-sm font-medium text-primary hover:bg-[color-mix(in_srgb,var(--primary)_12%,transparent)]";

/** A small labelled figure under the net worth (held, cards, loans…). */
function Part({ icon, label, amount, currency, tone }: { icon: IconName; label: string; amount: Dec; currency: string; tone?: string }) {
  return (
    <div className="flex min-w-0 items-center gap-2.5 rounded-2xl bg-[color-mix(in_srgb,var(--text)_5%,transparent)] px-3 py-2">
      <Icon name={icon} className="size-5 text-muted" />
      <div className="min-w-0">
        <p className="text-xs text-muted">{label}</p>
        <p className="truncate text-sm font-semibold"><Money amount={amount} currency={currency} tone={tone} /></p>
      </div>
    </div>
  );
}

/** One of this cycle's figures, with its tinted icon. */
function Stat({ icon, label, amount, currency, tone, color }: { icon: IconName; label: string; amount: Dec; currency: string; tone?: "INCOME" | "EXPENSE"; color: string }) {
  return (
    <div className="flex items-center gap-3">
      <span className="grid size-11 shrink-0 place-items-center rounded-2xl" style={{ background: `color-mix(in srgb, ${color} 16%, transparent)`, color }}>
        <Icon name={icon} />
      </span>
      <div className="min-w-0">
        <p className="text-sm text-muted">{label}</p>
        <p className="truncate text-xl font-bold tracking-tight sm:text-2xl"><Money amount={amount} currency={currency} tone={tone} /></p>
      </div>
    </div>
  );
}

export default async function Home({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const user = await requireUser();
  const sp = await searchParams;
  const hidden = await amountsHidden();
  const v = await homeView(await getDb(), user.id, sp);
  if (!v) return (<><PageHeader title="Home" sub="Welcome to Kharcha Paani" /><NoData /><InstallApp className="mt-4 max-w-4xl" /></>);
  const href = (changes: Record<string, string | null>) => hrefWith("/", sp, changes);
  const cur = v.currency;
  const nw = v.netWorth;
  const f = v.figures;
  const leftOut = [...new Set([...f.leftOut, ...nw.leftOut.keys()])];
  const profileName = v.profile == null ? "All" : v.profiles.find((p) => p.id === v.profile)?.name ?? "All";
  const up = !f.change.isNegative() && !f.change.isZero();

  return (
    <>
      <PageHeader title="Home" sub={asOfText(v.base.backupCreated)}>
        {v.profiles.length > 1 && (
          <Menu label="Profile" value={profileName} items={[
            { href: href({ profile: "all" }), text: "All profiles", current: v.profile == null },
            ...v.profiles.map((p) => ({ href: href({ profile: String(p.id) }), text: p.name, current: v.profile === p.id })),
          ]} />
        )}
        <Menu label="Currency" value={v.unified ? `All in ${cur}` : cur} groups={[
          { label: "Show figures in", items: v.currencies.map((c) => ({ href: href({ cur: c }), text: c, current: c === cur })) },
          { label: "Totals", items: [
            { href: href({ unified: "0" }), text: "Each currency on its own", current: !v.unified },
            { href: href({ unified: "1" }), text: `Everything converted to ${cur}`, current: v.unified },
          ] },
        ]} />
        {v.recent.length > 0 && (
          <Link href="/transactions/new" className="inline-flex min-h-11 items-center gap-2 rounded-full bg-primary px-4 text-sm font-semibold text-on-primary"><Icon name="plus" className="size-4" />Add transaction</Link>
        )}
      </PageHeader>

      {v.recent.length === 0 && (
        <Card className="mb-4">
          <h2 className="text-lg font-semibold">Add your first expense</h2>
          <p className="mt-1 mb-4 text-sm text-muted">Add an account too if you want its balance kept for you. You can also leave accounts out and only note what you spend.</p>
          <div className="flex flex-wrap gap-3">
            <Link href="/transactions/new" className="inline-flex min-h-11 items-center gap-2 rounded-full bg-primary px-4 text-sm font-semibold text-on-primary"><Icon name="plus" className="size-4" />Add transaction</Link>
            <AddAccount currency={cur} tone="plain" />
          </div>
        </Card>
      )}

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-12">
        <Card className="xl:col-span-7">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="min-w-0">
              <h2 className="text-sm font-medium text-muted">Net worth{v.unified ? `, all in ${cur}` : ""}</h2>
              {nw.total == null ? <p className="mt-1 text-muted">No accounts counted.</p> : (
                <p className="mt-1 text-4xl font-bold tracking-tight sm:text-5xl"><Money amount={nw.total} currency={cur} /></p>
              )}
            </div>
            {v.trend.length > 0 && (
              <nav aria-label="Trend period" className="flex rounded-full bg-[color-mix(in_srgb,var(--text)_6%,transparent)] p-1">
                {(Object.keys(RANGE_LABELS) as (keyof typeof RANGE_LABELS)[]).map((r) => (
                  <Link key={r} href={href({ range: r })} scroll={false} aria-current={v.range === r ? "true" : undefined} aria-label={RANGE_NAMES[r]}
                    className="inline-flex min-h-9 min-w-11 items-center justify-center rounded-full px-3 text-sm text-muted aria-[current=true]:bg-card aria-[current=true]:font-semibold aria-[current=true]:text-text aria-[current=true]:shadow-sm">
                    {RANGE_LABELS[r]}
                  </Link>
                ))}
              </nav>
            )}
          </div>

          {nw.detail && (
            <div className="mt-4 grid grid-cols-[repeat(auto-fill,minmax(10.5rem,1fr))] gap-2">
              <Part icon="wallet" label="Held" amount={nw.detail.assets} currency={cur} />
              {!nw.detail.cards.isZero() && <Part icon="card" label="Cards owed" amount={nw.detail.cards} currency={cur} tone="CREDIT" />}
              {!nw.detail.loans.isZero() && <Part icon="bank" label="Loans owed" amount={nw.detail.loans} currency={cur} tone="LOAN" />}
              {!nw.detail.receivables.isZero() && <Part icon="person" label="Lent" amount={nw.detail.receivables} currency={cur} />}
              {!nw.detail.payables.isZero() && <Part icon="person" label="Borrowed" amount={nw.detail.payables} currency={cur} />}
            </div>
          )}
          {nw.others.length > 0 && (
            <p className="mt-3 text-sm text-muted">
              Also, each on its own: {nw.others.map((t, i) => <span key={t.currency}>{i > 0 && " · "}<Link className="font-medium text-primary hover:underline" href={href({ cur: t.currency })}><Money amount={t.net} currency={t.currency} /></Link></span>)}
            </p>
          )}
          {nw.leftOut.size > 0 && (
            <p className="mt-2 text-sm text-muted">Left out, no rate to {cur}: {[...nw.leftOut].map(([c, a], i) => <span key={c}>{i > 0 && " · "}<Money amount={a} currency={c} /></span>)}</p>
          )}

          <div className="mt-5">
            {v.trend.length === 0 ? <p className="text-sm text-muted">Not enough balance history for a trend yet.</p> : (
              <LineChart title={`Net worth in ${cur}, ${v.trendDaily ? `last ${v.trend.length - 1} days` : RANGE_NAMES[v.range]}`} head={["Date", "Net worth"]}
                axis={hidden ? null : { currency: cur }} note={v.trendDaily ? `Last ${v.trend.length - 1} days, a point a day while the history is short` : undefined}
                points={v.trend.map((p) => ({ label: v.trendDaily || p.date === v.base.today ? formatShortDay(p.date) : formatMonth(p.date), value: Number(p.net.toFixed()), text: formatMoney(hidden, p.net, cur) }))} />
            )}
          </div>
        </Card>

        <Card className="flex flex-col xl:col-span-5">
          <CardHead title="This cycle">
            <span className="text-sm text-muted">{formatShortDay(v.cycle[0])} – {formatShortDay(v.cycle[1])}</span>
          </CardHead>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-3 xl:grid-cols-1">
            <Stat icon="arrowIn" label="Income" amount={f.income} currency={cur} tone="INCOME" color="var(--income)" />
            <Stat icon="arrowOut" label="Spent" amount={f.spent} currency={cur} tone="EXPENSE" color="var(--expense)" />
            <Stat icon="scale" label="Net" amount={f.net} currency={cur} color="var(--primary)" />
          </div>
          <div className="mt-5 rounded-2xl bg-[color-mix(in_srgb,var(--text)_5%,transparent)] p-3 text-sm xl:mt-auto">
            {f.change.isZero() ? <p>Spent the same as at this point last cycle.</p> : (
              <p className="flex flex-wrap items-center gap-x-2 gap-y-1">
                {f.changePercent != null && !hidden && (
                  <span className={`rounded-full px-2 py-0.5 text-xs font-bold ${up ? "bg-[color-mix(in_srgb,var(--expense)_16%,transparent)] text-expense" : "bg-[color-mix(in_srgb,var(--income)_16%,transparent)] text-income"}`}>
                    {f.changePercent > 0 ? "+" : ""}{f.changePercent}%
                  </span>
                )}
                <span>
                  <Money amount={f.change.abs()} currency={cur} className="font-semibold" /> {up ? "more" : "less"} spent than at this point last cycle
                  <span className="text-muted"> (then <Money amount={f.lastSamePoint} currency={cur} />)</span>
                </span>
              </p>
            )}
            {leftOut.length > 0 && <p className="mt-2 text-muted">Left out for lack of a rate to {cur}: {leftOut.join(", ")}.</p>}
          </div>
        </Card>

        <Card className="xl:col-span-5">
          <CardHead title="Accounts"><Link href="/accounts" className={more}>All accounts <Icon name="arrowRight" className="size-4" /></Link></CardHead>
          {v.accounts.length === 0 ? <p className="text-muted">No accounts counted in net worth.</p> : (
            <ul>
              {v.accounts.slice(0, 6).map((a) => (
                <li key={a.key}>
                  <Link href={`/accounts/${encodeURIComponent(a.key)}`} className="-mx-2 flex min-h-16 items-center gap-3 rounded-2xl px-2 py-2 transition-colors hover:bg-[color-mix(in_srgb,var(--text)_6%,transparent)]">
                    <Avatar avatar={a.avatar} />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-medium">{a.label}</span>
                      <span className="block text-sm text-muted">{KIND_LABELS[a.kind]}</span>
                    </span>
                    <span className="shrink-0 text-right">
                      <Money amount={a.balance} currency={a.currency} tone={a.kind === "CARDS" ? "CREDIT" : a.kind === "LOANS" ? "LOAN" : undefined} className="font-semibold" />
                      {a.kind !== "ASSETS" && <span className="block text-xs text-muted">{a.kind === "CARDS" ? "outstanding" : "owed"}</span>}
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </Card>

        <Card className="xl:col-span-7">
          <CardHead title="Recent transactions">
            <Link href={v.profile == null ? "/transactions?profile=all" : `/transactions?profile=${v.profile}`} className={more}>All transactions <Icon name="arrowRight" className="size-4" /></Link>
          </CardHead>
          {v.recent.length === 0 ? <p className="text-muted">No transactions yet.</p> : <TxList rows={v.recent} label="Recent transactions" today={v.base.today} />}
        </Card>
      </div>
    </>
  );
}
