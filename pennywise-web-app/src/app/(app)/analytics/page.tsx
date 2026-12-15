import Link from "next/link";
import { asOfText } from "@/components/AsOf";
import { Avatar } from "@/components/Avatar";
import { Chips } from "@/components/Chips";
import { Donut, Heatmap } from "@/components/charts";
import { BarChart, LineChart } from "@/components/plot";
import { sliceColors } from "@/components/chart-math";
import { Icon } from "@/components/icons";
import { Menu } from "@/components/Menu";
import { Money, formatMoney } from "@/components/money";
import { Empty, NoData } from "@/components/states";
import { rowLink } from "@/components/People";
import { Button, Card, PageHeader, Pill, SectionHead } from "@/components/ui";
import { TYPE_LABELS, formatDay, formatMonth, formatMonthName, formatShortDay, hrefWith } from "@/components/format";
import { TYPE_FILTERS } from "@/core/analytics";
import { dayOfWeek } from "@/core/dates";
import { type PeriodSpend, midpoint } from "@/core/periods";
import { getDb } from "@/server/db";
import { PERIODS, type Period, analyticsView } from "@/server/queries/analytics";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";

export const metadata = { title: "Analytics · Kharcha Paani" };

type View = NonNullable<Awaited<ReturnType<typeof analyticsView>>>;

/** "12% less than this point in October" (PeriodChangeChip): green when that is good news in this view, red when it isn't. */
function ChangeChip({ change: c, type, name }: { change: NonNullable<NonNullable<View["history"]>["change"]>; type: View["type"]; name: (p: PeriodSpend) => string }) {
  const same = c.percent.isZero();
  const spend = type === "EXPENSE" || type === "SPENDING" || type === "CREDIT";
  const good = same ? null : spend ? !c.isUp : type === "INCOME" ? c.isUp : null;
  const point = `${c.toDate ? "this point in " : ""}${name(c.previous)}`;
  return (
    <p className={`inline-flex min-h-8 items-center gap-1.5 rounded-full py-1 pr-3.5 pl-2.5 text-sm font-semibold ${good == null ? "bg-high" : good ? "bg-[color-mix(in_srgb,var(--income)_16%,transparent)]" : "bg-[color-mix(in_srgb,var(--expense)_16%,transparent)]"}`}>
      <Icon name={same ? "trendFlat" : c.isUp ? "trendUp" : "trendDown"} className={`size-4 ${good == null ? "text-muted" : good ? "text-income" : "text-expense"}`} />
      <span>{same ? `Same as ${point}` : `${c.percent.toFixed()}% ${c.isUp ? "more" : "less"} than ${point}`}</span>
    </p>
  );
}

/** Where the cycle is heading (ForecastSection), and by how much that is over the usual. */
function Forecast({ forecast: f, currency }: { forecast: NonNullable<View["forecast"]>; currency: string }) {
  return (
    <div className="mt-4 border-t border-line/60 pt-4">
      <h3 className="text-xs font-bold tracking-widest text-muted uppercase">Forecast for {formatShortDay(f.periodEnd)}</h3>
      <p className="text-xl leading-7 font-semibold"><Money amount={f.projected} currency={currency} /></p>
      {f.overUsual && (
        <div className="mt-2 rounded-2xl bg-high px-4 py-3 text-sm">
          <p className="font-bold text-expense">About <Money amount={f.overUsual} currency={currency} /> above your usual</p>
          {f.dailyToStayAtUsual && f.usual && <p className="mt-0.5 text-muted">Spend under <Money amount={f.dailyToStayAtUsual} currency={currency} /> a day to stay at <Money amount={f.usual} currency={currency} />.</p>}
        </div>
      )}
    </div>
  );
}

export default async function AnalyticsPage({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const user = await requireUser();
  const sp = await searchParams;
  const hidden = await amountsHidden();
  const v = await analyticsView(await getDb(), user.id, sp);
  if (!v) return (<><PageHeader title="Analytics" /><NoData /></>);
  const href = (changes: Record<string, string | null>) => hrefWith("/analytics", sp, changes);
  const s = v.summary;
  const cur = v.currency;
  const money = (a: Parameters<typeof formatMoney>[1]) => formatMoney(hidden, a, cur);
  const bucketLabel = (d: string) => (v.bucket === "DAY" ? formatShortDay(d) : v.bucket === "MONTH" ? formatMonth(d) : d.slice(0, 4));
  const windowText = `${formatShortDay(v.window[0])} – ${formatDay(v.window[1])}`;
  const view = TYPE_LABELS[v.type]!.toLowerCase();
  const profileName = v.profile == null ? "All" : v.profiles.find((p) => p.id === v.profile)?.name ?? "All";
  const colors = sliceColors(s.categories.length);
  const top = s.categories[0];
  const trend = v.trend.map((p) => ({ label: bucketLabel(p.date), value: Number(p.amount.toFixed()), text: money(p.amount) }));
  const trendHead: [string, string] = [v.bucket === "DAY" ? "Day" : v.bucket === "MONTH" ? "Month" : "Year", "Amount"];
  const trendTitle = `${TYPE_LABELS[v.type]} by ${v.bucket.toLowerCase()}, ${windowText}`;
  const categoryRow = (c: (typeof s.categories)[number], i: number) => (
    <li key={c.name}>
      <Link href={href({ category: c.name })} aria-label={`${c.name}: ${money(c.amount)}, ${c.percentage.toFixed(1)}%. Show only this category`} className={rowLink}>
        <span className="shrink-0 rounded-full p-0.5 ring-2" style={{ "--tw-ring-color": colors[i] } as React.CSSProperties}><Avatar avatar={v.categoryAvatars[c.name]!} size={40} /></span>
        <span className="min-w-0 flex-1">
          <span className="flex items-baseline justify-between gap-3"><span className="min-w-0 truncate font-medium">{c.name}</span><Money amount={c.amount} currency={cur} fit={13} className="shrink-0 font-semibold" /></span>
          <span className="mt-1.5 flex items-center gap-2 text-xs text-muted">
            <span className="h-1.5 flex-1 overflow-hidden rounded-full bg-high"><span className="block h-full rounded-full" style={{ width: `${Math.max(2, Math.min(100, c.percentage))}%`, background: colors[i] }} /></span>
            <span className="w-11 text-right tabular-nums">{c.percentage.toFixed(1)}%</span>
          </span>
        </span>
      </Link>
    </li>
  );
  const SHOWN = 7;
  // The bars' heights give the amounts away, so they go while amounts are hidden, as on the phone.
  const history = hidden ? null : v.history;
  const fy = (p: PeriodSpend) => `FY${String((Number(p.start.slice(0, 4)) + 1) % 100).padStart(2, "0")}`;
  const periodName = (p: PeriodSpend) => (history?.kind === "FINANCIAL_YEAR" ? fy(p) : formatMonthName(midpoint(p)));
  const periodDays = (p: PeriodSpend) => `${periodName(p)}, ${formatShortDay(p.start)} – ${formatDay(p.end)}`;
  return (
    <>
      <PageHeader title="Analytics" sub={asOfText(v.base) ?? undefined} />

      <div className="mb-4">
        <Chips label="Period" items={(Object.keys(PERIODS) as Period[]).map((p) => ({ href: href({ period: p }), text: PERIODS[p], current: v.period === p }))} />
        <Chips label="Type" items={TYPE_FILTERS.map((t) => ({ href: href({ type: t, category: null }), text: TYPE_LABELS[t]!.replace(" (expense and card)", ""), current: v.type === t }))} />
        <div className="mt-1 flex flex-wrap gap-2">
          {v.profiles.length > 1 && (
            <Menu label="Profile" value={profileName} items={[
              { href: href({ profile: "all" }), text: "All profiles", current: v.profile == null },
              ...v.profiles.map((p) => ({ href: href({ profile: String(p.id) }), text: p.name, current: v.profile === p.id })),
            ]} />
          )}
          <Menu label="Currency" value={v.unified ? `All in ${cur}` : cur} groups={[
            { label: "Show figures in", items: [...new Set([...v.currencies, cur])].map((c) => ({ href: href({ cur: c }), text: c, current: c === cur })) },
            { label: "Totals", items: [
              { href: href({ unified: "0" }), text: `Only ${cur} transactions`, current: !v.unified },
              { href: href({ unified: "1" }), text: `Everything converted to ${cur}`, current: v.unified },
            ] },
          ]} />
          {v.category && (
            <Link href={href({ category: null })} aria-label={`Remove filter: ${v.category}`} className="press inline-flex min-h-11 max-w-full items-center gap-2 rounded-full bg-fill pr-3 pl-4 text-sm font-semibold"><span className="truncate">{v.category}</span><Icon name="close" className="size-4" /></Link>
          )}
        </div>
        {v.period === "custom" && (
          <form method="get" className="mt-3 max-w-xl" aria-label="Custom period">
            {Object.entries(sp).filter(([k]) => !["from", "to", "page"].includes(k)).map(([k, val]) => <input key={k} type="hidden" name={k} value={Array.isArray(val) ? val[0] : val} />)}
            <div className="rows grid-cols-2! *:rounded-lg!">
              <label className="field"><span className="label">From</span><input type="date" name="from" defaultValue={v.window[0]} /></label>
              <label className="field"><span className="label">To</span><input type="date" name="to" defaultValue={v.window[1]} /></label>
            </div>
            <p className="mt-2 text-right"><Button>Show</Button></p>
          </form>
        )}
      </div>

      <div className="grid grid-cols-1 items-start gap-x-6 gap-y-5 xl:grid-cols-2">
        <Card>
          <div className="flex flex-wrap items-center justify-between gap-x-2 gap-y-2">
            <div className="min-w-0">
              <h2 className="text-xs font-bold tracking-widest text-muted uppercase">Total{v.unified ? `, all in ${cur}` : ""}</h2>
              <p className="rounded-type text-[clamp(22px,6.6vw,30px)] leading-10 font-bold"><Money amount={s.total} currency={cur} fit={15} /></p>
            </div>
            <span className="inline-flex min-h-10 items-center gap-2 rounded-[14px] bg-high px-3 text-sm font-semibold"><Icon name="receipt" className="text-muted" />{s.transactionCount.toLocaleString("en-IN")} {s.transactionCount === 1 ? "transaction" : "transactions"}</span>
          </div>
          <p className="mt-1 text-sm text-muted">{TYPE_LABELS[v.type]}, {windowText}</p>
          {history && (
            <div className="mt-4 space-y-3">
              {history.change && <ChangeChip change={history.change} type={v.type} name={periodName} />}
              {history.periods.some((p) => p.hasData) && (
                <BarChart title={`${TYPE_LABELS[v.type]} in this ${history.kind === "CYCLE" ? "cycle" : "financial year"} and the five before`} axis={{ currency: cur }} height={150}
                  points={history.periods.map((p) => ({
                    label: periodDays(p), tick: history.kind === "FINANCIAL_YEAR" ? fy(p) : formatMonthName(midpoint(p)).slice(0, 3),
                    value: Number(p.amount.toFixed()), text: p.hasData ? money(p.amount) : "No transactions", empty: !p.hasData,
                  }))} />
              )}
            </div>
          )}
          {s.transactionCount > 0 && (
            <div className="mt-4 flex items-end justify-between gap-4 border-t border-line/60 pt-4">
              <div className="min-w-0"><h3 className="text-xs font-bold tracking-widest text-muted uppercase">Average</h3><p className="text-sm text-muted"><Money amount={s.average} currency={cur} className="block text-lg leading-6 font-bold text-text" />per transaction</p></div>
              {top && !v.category && (
                <p className="min-w-0 text-right text-xs text-muted">
                  <span className="mb-1 inline-flex max-w-full items-center gap-2 rounded-xl bg-high px-2.5 py-1.5 text-sm font-medium text-text"><Avatar avatar={v.categoryAvatars[top.name]!} size={22} /><span className="truncate">{top.name}</span></span>
                  <span className="block">{top.percentage.toFixed(1)}% of total</span>
                </p>
              )}
            </div>
          )}
          {v.forecast && <Forecast forecast={v.forecast} currency={cur} />}
          {!s.refundNettedFromTotal.isZero() && (
            <p className="mt-3 text-sm text-muted">Refunds of <Money amount={s.refundNettedFromTotal} currency={cur} /> are taken off the total, so the categories add up to more.</p>
          )}
          {v.leftOut.length > 0 && <p className="mt-2 text-sm text-muted">Left out for lack of a rate to {cur}: {v.leftOut.join(", ")}.</p>}
        </Card>

        {s.transactionCount === 0 ? <Empty>No {view} in this period.<br />Try another period, type or currency.</Empty> : (
          <>
            <section className="min-w-0">
              <SectionHead title="Trend" />
              <Card>
                {v.bucket === "DAY" ? <LineChart title={trendTitle} head={trendHead} axis={hidden ? null : { currency: cur }} points={trend} />
                  : <BarChart title={trendTitle} head={trendHead} axis={hidden ? null : { currency: cur }} points={trend} />}
              </Card>
            </section>

            <section className="min-w-0">
              <SectionHead title="Top categories" />
              <div className="space-y-2">
                <Card className="px-2! sm:px-5!">
                  <Donut title={`${TYPE_LABELS[v.type]} by category`} center={{ label: v.category ?? "All", text: money(s.total) }}
                    slices={s.categories.map((c, i) => ({ label: c.name, value: Number(c.amount.toFixed()), text: money(c.amount), color: colors[i]! }))} />
                </Card>
                <ul className="rows" aria-label="Categories">{s.categories.slice(0, SHOWN).map(categoryRow)}</ul>
                {s.categories.length > SHOWN && (
                  <details className="fold group">
                    <summary className="press mx-auto flex min-h-11 w-fit items-center gap-1 rounded-full bg-card pr-3 pl-5 text-sm group-open:mb-2">{s.categories.length - SHOWN} more<Icon name="chevron" className="transition-transform group-open:rotate-180" /></summary>
                    <ul className="rows" aria-label="More categories">{s.categories.slice(SHOWN).map((c, i) => categoryRow(c, i + SHOWN))}</ul>
                  </details>
                )}
              </div>
            </section>

            <section className="min-w-0">
              <SectionHead title="Top merchants" />
              <ol className="rows">
                {s.merchants.map((m) => (
                  <li key={m.name} className="flex min-h-18 items-center gap-3 p-3">
                    <Avatar avatar={v.merchantAvatars[m.name]!} />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-medium">{m.name}</span>
                      <span className="mt-0.5 flex gap-1"><Pill>{m.transactionCount} {m.transactionCount === 1 ? "time" : "times"}</Pill>{m.isSubscription && <Pill>Recurring</Pill>}</span>
                    </span>
                    <Money amount={m.amount} currency={cur} fit={13} className="shrink-0 font-semibold tracking-[.02em]" />
                  </li>
                ))}
              </ol>
            </section>

            <section className="min-w-0 xl:col-span-2">
              <SectionHead title="By day" />
              <Card>
                <Heatmap title={`${TYPE_LABELS[v.type]} per day, ${windowText}; days with none are left out`} color={v.type === "INCOME" ? "var(--income)" : "var(--heat)"}
                  days={v.days.map((d) => ({ date: d.date, weekday: dayOfWeek(d.date), label: formatDay(d.date), value: Number(d.amount.toFixed()), text: money(d.amount) }))} />
              </Card>
            </section>
          </>
        )}
      </div>
    </>
  );
}
