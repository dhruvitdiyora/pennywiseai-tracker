import Link from "next/link";
import { AsOf } from "@/components/AsOf";
import { Chips } from "@/components/Chips";
import { BarChart, Donut, Heatmap } from "@/components/charts";
import { Money, formatMoney } from "@/components/money";
import { NoData } from "@/components/states";
import { Card, Title } from "@/components/ui";
import { TYPE_LABELS, formatDay, formatMonth, formatShortDay, hrefWith } from "@/components/format";
import { TYPE_FILTERS } from "@/core/analytics";
import { dayOfWeek } from "@/core/dates";
import { getDb } from "@/server/db";
import { PERIODS, type Period, analyticsView } from "@/server/queries/analytics";
import { amountsHidden } from "@/server/privacy";
import { requireOwner } from "@/server/session";

export const metadata = { title: "Analytics · PennyWise" };

const PALETTE = ["var(--primary)", "var(--income)", "var(--credit)", "var(--transfer)", "var(--investment)", "var(--loan)", "var(--expense)", "var(--neutral)"];
const colorOf = (colors: Record<string, string>, name: string, i: number) =>
  /^#[0-9a-f]{6}([0-9a-f]{2})?$/i.test(colors[name] ?? "") ? colors[name]! : PALETTE[i % PALETTE.length]!;

const field = "mt-1 block min-h-11 w-full min-w-0 rounded-2xl border border-line bg-high px-3 text-text";

export default async function AnalyticsPage({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  await requireOwner();
  const sp = await searchParams;
  const hidden = await amountsHidden();
  const v = await analyticsView(await getDb(), sp);
  if (!v) return (<><Title>Analytics</Title><NoData /></>);
  const href = (changes: Record<string, string | null>) => hrefWith("/analytics", sp, changes);
  const s = v.summary;
  const cur = v.currency;
  const money = (a: Parameters<typeof formatMoney>[1]) => formatMoney(hidden, a, cur);
  const bucketLabel = (d: string) => (v.bucket === "DAY" ? formatShortDay(d) : v.bucket === "MONTH" ? formatMonth(d) : d.slice(0, 4));
  const windowText = `${formatShortDay(v.window[0])} – ${formatDay(v.window[1])}`;
  const view = TYPE_LABELS[v.type]!.toLowerCase();
  return (
    <>
      <Title>Analytics</Title>
      <AsOf created={v.base.backupCreated} />

      <div className="mb-4 space-y-2">
        <Chips label="Period" items={(Object.keys(PERIODS) as Period[]).map((p) => ({ href: href({ period: p }), text: PERIODS[p], current: v.period === p }))} />
        {v.period === "custom" && (
          <form method="get" className="flex flex-wrap items-end gap-2" aria-label="Custom period">
            {Object.entries(sp).filter(([k]) => !["from", "to", "page"].includes(k)).map(([k, val]) => <input key={k} type="hidden" name={k} value={Array.isArray(val) ? val[0] : val} />)}
            <label className="min-w-0 text-sm text-muted">From<input type="date" name="from" defaultValue={v.window[0]} className={field} /></label>
            <label className="min-w-0 text-sm text-muted">To<input type="date" name="to" defaultValue={v.window[1]} className={field} /></label>
            <button className="min-h-11 cursor-pointer rounded-full bg-primary px-5 font-medium text-on-primary">Show</button>
          </form>
        )}
        <Chips label="Type" items={TYPE_FILTERS.map((t) => ({ href: href({ type: t, category: null }), text: TYPE_LABELS[t]!.replace(" (expense and card)", ""), current: v.type === t }))} />
        <Chips label="Profile" items={[
          { href: href({ profile: "all" }), text: "All", current: v.profile == null },
          ...v.profiles.map((p) => ({ href: href({ profile: String(p.id) }), text: p.name, current: v.profile === p.id })),
        ]} />
        <Chips label="Currency" items={[...new Set([...v.currencies, cur])].map((c) => ({ href: href({ cur: c }), text: c, current: c === cur }))} />
        <Chips label="Totals" items={[
          { href: href({ unified: "0" }), text: "One currency", current: !v.unified },
          { href: href({ unified: "1" }), text: `All in ${cur}`, current: v.unified },
        ]} />
      </div>

      <Card className="mb-4">
        <h2 className="text-sm text-muted">{TYPE_LABELS[v.type]} · {windowText}{v.unified ? `, all in ${cur}` : ""}{v.category ? ` · ${v.category}` : ""}</h2>
        <p className="text-4xl font-bold tracking-tight"><Money amount={s.total} currency={cur} /></p>
        <p className="mt-1 text-sm text-muted">
          {s.transactionCount} {s.transactionCount === 1 ? "transaction" : "transactions"}
          {s.transactionCount > 0 && <> · average <Money amount={s.average} currency={cur} /></>}
        </p>
        {!s.refundNettedFromTotal.isZero() && (
          <p className="mt-1 text-sm text-muted">Refunds of <Money amount={s.refundNettedFromTotal} currency={cur} /> are taken off the total, so the categories add up to more.</p>
        )}
        {v.leftOut.length > 0 && <p className="mt-1 text-sm text-muted">Left out for lack of a rate to {cur}: {v.leftOut.join(", ")}.</p>}
        {v.category && <p className="mt-2"><Link href={href({ category: null })} className="text-sm text-primary underline">Show every category</Link></p>}
      </Card>

      {s.transactionCount === 0 ? (
        <Card className="text-muted">No {view} in this period. Try another period, type or currency.</Card>
      ) : (
        <>
          <Card className="mb-4">
            <h2 className="mb-3 text-lg font-semibold">Trend</h2>
            <BarChart title={`${TYPE_LABELS[v.type]} by ${v.bucket.toLowerCase()}, ${windowText}`} head={[v.bucket === "DAY" ? "Day" : v.bucket === "MONTH" ? "Month" : "Year", "Amount"]}
              color={v.type === "INCOME" ? "var(--income)" : v.type === "TRANSFER" ? "var(--transfer)" : v.type === "INVESTMENT" ? "var(--investment)" : "var(--expense)"}
              points={v.trend.map((p) => ({ label: bucketLabel(p.date), value: Number(p.amount.toFixed()), text: money(p.amount) }))} />
          </Card>

          <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
            <Card>
              <h2 className="mb-3 text-lg font-semibold">Categories</h2>
              <div className="flex flex-col gap-4">
                <Donut title={`${TYPE_LABELS[v.type]} by category`}
                  slices={s.categories.map((c, i) => ({ label: c.name, value: Number(c.amount.toFixed()), text: money(c.amount), color: colorOf(v.colors, c.name, i) }))} />
                <ul className="divide-y divide-line">
                  {s.categories.map((c, i) => (
                    <li key={c.name}>
                      <Link href={href({ category: c.name })} className="flex min-h-12 items-center gap-3 py-2 hover:bg-high">
                        <span aria-hidden="true" className="size-3 shrink-0 rounded-full" style={{ background: colorOf(v.colors, c.name, i) }} />
                        <span className="min-w-0 flex-1 truncate">{c.name}<span className="block text-xs text-muted">{c.transactionCount} · {c.percentage.toFixed(1)}%</span></span>
                        <Money amount={c.amount} currency={cur} className="shrink-0" />
                      </Link>
                    </li>
                  ))}
                </ul>
              </div>
            </Card>
            <Card>
              <h2 className="mb-2 text-lg font-semibold">Top merchants</h2>
              <ol className="divide-y divide-line">
                {s.merchants.map((m) => (
                  <li key={m.name} className="flex min-h-12 items-center justify-between gap-3 py-2">
                    <span className="min-w-0 truncate">{m.name}<span className="block text-xs text-muted">{m.transactionCount} {m.transactionCount === 1 ? "time" : "times"}{m.isSubscription ? " · recurring" : ""}</span></span>
                    <Money amount={m.amount} currency={cur} className="shrink-0" />
                  </li>
                ))}
              </ol>
            </Card>
          </div>

          <Card className="mt-4">
            <h2 className="mb-3 text-lg font-semibold">By day</h2>
            <Heatmap title={`${TYPE_LABELS[v.type]} per day, ${windowText}; days with none are left out`}
              color={v.type === "INCOME" ? "var(--income)" : "var(--expense)"}
              days={v.days.map((d) => ({ date: d.date, weekday: dayOfWeek(d.date), label: formatDay(d.date), value: Number(d.amount.toFixed()), text: money(d.amount) }))} />
          </Card>
        </>
      )}
    </>
  );
}
