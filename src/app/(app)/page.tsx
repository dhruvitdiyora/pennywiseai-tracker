import Link from "next/link";
import { AsOf } from "@/components/AsOf";
import { Chips } from "@/components/Chips";
import { LineChart } from "@/components/charts";
import { Money, formatMoney } from "@/components/money";
import { NoData } from "@/components/states";
import { TxList } from "@/components/TxList";
import { Card, Title } from "@/components/ui";
import { formatDay, formatMonth, formatShortDay, hrefWith } from "@/components/format";
import { getDb } from "@/server/db";
import { homeView } from "@/server/queries/home";
import { amountsHidden } from "@/server/privacy";
import { requireOwner } from "@/server/session";

export const metadata = { title: "Home · PennyWise" };

const RANGE_LABELS = { "6m": "6 months", "1y": "1 year", all: "All" } as const;

export default async function Home({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  await requireOwner();
  const sp = await searchParams;
  const hidden = await amountsHidden();
  const v = await homeView(await getDb(), sp);
  if (!v) return (<><Title>Home</Title><NoData /></>);
  const href = (changes: Record<string, string | null>) => hrefWith("/", sp, changes);
  const cur = v.currency;
  const nw = v.netWorth;
  const f = v.figures;
  const leftOut = [...new Set([...f.leftOut, ...nw.leftOut.keys()])];
  return (
    <>
      <Title>Home</Title>
      <AsOf created={v.base.backupCreated} />

      <div className="mb-4 space-y-2">
        <Chips label="Profile" items={[
          { href: href({ profile: "all" }), text: "All", current: v.profile == null },
          ...v.profiles.map((p) => ({ href: href({ profile: String(p.id) }), text: p.name, current: v.profile === p.id })),
        ]} />
        <Chips label="Currency" items={v.currencies.map((c) => ({ href: href({ cur: c }), text: c, current: c === cur }))} />
        <Chips label="Totals" items={[
          { href: href({ unified: "0" }), text: "Each currency", current: !v.unified },
          { href: href({ unified: "1" }), text: `All in ${cur}`, current: v.unified },
        ]} />
      </div>

      <Card className="mb-4">
        <h2 className="text-sm text-muted">Net worth{v.unified ? `, all in ${cur}` : ""}</h2>
        {nw.total == null ? <p className="mt-1 text-muted">No accounts counted.</p> : (
          <p className="text-4xl font-bold tracking-tight sm:text-5xl"><Money amount={nw.total} currency={cur} /></p>
        )}
        {nw.detail && (
          <p className="mt-1 text-sm text-muted">
            Held <Money amount={nw.detail.assets} currency={cur} />
            {!nw.detail.cards.isZero() && <> · cards <Money amount={nw.detail.cards} currency={cur} /></>}
            {!nw.detail.loans.isZero() && <> · loans <Money amount={nw.detail.loans} currency={cur} /></>}
            {!nw.detail.receivables.isZero() && <> · lent <Money amount={nw.detail.receivables} currency={cur} /></>}
            {!nw.detail.payables.isZero() && <> · borrowed <Money amount={nw.detail.payables} currency={cur} /></>}
          </p>
        )}
        {nw.others.length > 0 && (
          <p className="mt-1 text-sm text-muted">
            Also, each on its own: {nw.others.map((t, i) => <span key={t.currency}>{i > 0 && " · "}<Link className="underline" href={href({ cur: t.currency })}><Money amount={t.net} currency={t.currency} /></Link></span>)}
          </p>
        )}
        {nw.leftOut.size > 0 && (
          <p className="mt-1 text-sm text-muted">Left out, no rate to {cur}: {[...nw.leftOut].map(([c, a], i) => <span key={c}>{i > 0 && " · "}<Money amount={a} currency={c} /></span>)}</p>
        )}
        <div className="mt-4">
          <Chips label="Trend" items={(Object.keys(RANGE_LABELS) as (keyof typeof RANGE_LABELS)[]).map((r) => ({ href: href({ range: r }), text: RANGE_LABELS[r], current: v.range === r }))} />
          {v.trend.length === 0 ? <p className="mt-3 text-sm text-muted">Not enough balance history for a trend yet.</p> : (
            <div className="mt-3">
              <LineChart title={`Net worth in ${cur}, ${RANGE_LABELS[v.range].toLowerCase()}`} head={["Date", "Net worth"]}
                points={v.trend.map((p) => ({ label: p.date === v.base.today ? `${formatDay(p.date)} (now)` : formatMonth(p.date), value: Number(p.net.toFixed()), text: formatMoney(hidden, p.net, cur) }))} />
            </div>
          )}
        </div>
      </Card>

      <Card className="mb-4">
        <h2 className="text-lg font-semibold">This cycle</h2>
        <p className="mb-3 text-sm text-muted">{formatShortDay(v.cycle[0])} – {formatDay(v.cycle[1])}{v.unified ? `, all in ${cur}` : `, ${cur}`}</p>
        <dl className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          {([["Income", f.income, "INCOME"], ["Spent", f.spent, "EXPENSE"], ["Net", f.net, undefined]] as const).map(([label, amount, tone]) => (
            <div key={label} className="rounded-2xl bg-high p-4">
              <dt className="text-sm text-muted">{label}</dt>
              <dd className="text-2xl font-bold"><Money amount={amount} currency={cur} tone={tone} /></dd>
            </div>
          ))}
        </dl>
        <p className="mt-3 text-sm">
          {f.change.isZero() ? <>Spent the same as at this point last cycle.</> : (
            <>
              <Money amount={f.change.abs()} currency={cur} tone={f.change.isNegative() ? "INCOME" : "EXPENSE"} />{" "}
              {f.change.isNegative() ? "less" : "more"} than at this point last cycle
              {f.changePercent != null && !hidden && ` (${f.changePercent > 0 ? "+" : ""}${f.changePercent}%)`}
              <span className="text-muted"> · then <Money amount={f.lastSamePoint} currency={cur} /></span>
            </>
          )}
        </p>
        {leftOut.length > 0 && <p className="mt-2 text-sm text-muted">Left out for lack of a rate to {cur}: {leftOut.join(", ")}.</p>}
      </Card>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card>
          <h2 className="mb-2 text-lg font-semibold">Accounts</h2>
          {v.accounts.length === 0 ? <p className="text-muted">No accounts counted in net worth.</p> : (
            <ul className="divide-y divide-line">
              {v.accounts.slice(0, 6).map((a) => (
                <li key={a.key}>
                  <Link href={`/accounts/${encodeURIComponent(a.key)}`} className="flex min-h-12 items-center justify-between gap-3 py-2 hover:bg-high">
                    <span className="min-w-0 truncate">{a.label}</span>
                    <span className="shrink-0 text-right">
                      <Money amount={a.balance} currency={a.currency} tone={a.kind === "CARDS" ? "CREDIT" : a.kind === "LOANS" ? "LOAN" : undefined} />
                      {a.kind !== "ASSETS" && <span className="block text-xs text-muted">{a.kind === "CARDS" ? "outstanding" : "owed"}</span>}
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
          <Link href="/accounts" className="mt-2 inline-flex min-h-11 items-center text-sm text-primary">All accounts →</Link>
        </Card>
        <Card>
          <h2 className="mb-2 text-lg font-semibold">Recent transactions</h2>
          {v.recent.length === 0 ? <p className="text-muted">No transactions yet.</p> : <TxList rows={v.recent} label="Recent transactions" />}
          <Link href={v.profile == null ? "/transactions?profile=all" : `/transactions?profile=${v.profile}`} className="mt-2 inline-flex min-h-11 items-center text-sm text-primary">All transactions →</Link>
        </Card>
      </div>
    </>
  );
}
