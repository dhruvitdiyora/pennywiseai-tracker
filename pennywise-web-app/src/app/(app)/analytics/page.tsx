import Link from "next/link";
import { asOfText } from "@/components/AsOf";
import { Avatar } from "@/components/Avatar";
import { Chips } from "@/components/Chips";
import { Donut, Heatmap } from "@/components/charts";
import { BarChart } from "@/components/plot";
import { Menu } from "@/components/Menu";
import { Money, formatMoney } from "@/components/money";
import { NoData } from "@/components/states";
import { Card, CardHead, PageHeader } from "@/components/ui";
import { TYPE_LABELS, formatDay, formatMonth, formatShortDay, hrefWith } from "@/components/format";
import { TYPE_FILTERS } from "@/core/analytics";
import { dayOfWeek } from "@/core/dates";
import type { Avatar as AvatarData } from "@/core/icons";
import { getDb } from "@/server/db";
import { PERIODS, type Period, analyticsView } from "@/server/queries/analytics";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";

export const metadata = { title: "Analytics · Kharcha Paani" };

const field = "mt-1 block min-h-11 w-full min-w-0 rounded-2xl border border-line bg-[color-mix(in_srgb,var(--card)_70%,transparent)] px-3 text-text";
const rowLink = "-mx-2 flex min-h-16 items-center gap-3 rounded-2xl px-2 py-2 transition-colors hover:bg-[color-mix(in_srgb,var(--text)_6%,transparent)]";

/** A category's colour in both themes, as the phone draws it; grey when it has none. */
const colorOf = (a: AvatarData | undefined) =>
  a && a.kind !== "brand" ? `light-dark(${a.tone.light}, ${a.tone.dark})` : "var(--neutral)";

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
  const color = v.type === "INCOME" ? "var(--income)" : v.type === "TRANSFER" ? "var(--transfer)" : v.type === "INVESTMENT" ? "var(--investment)" : "var(--expense)";
  const profileName = v.profile == null ? "All" : v.profiles.find((p) => p.id === v.profile)?.name ?? "All";
  return (
    <>
      <PageHeader title="Analytics" sub={asOfText(v.base.backupCreated)}>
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
      </PageHeader>

      <div className="mb-4 space-y-2">
        <Chips label="Period" items={(Object.keys(PERIODS) as Period[]).map((p) => ({ href: href({ period: p }), text: PERIODS[p], current: v.period === p }))} />
        <Chips label="Type" items={TYPE_FILTERS.map((t) => ({ href: href({ type: t, category: null }), text: TYPE_LABELS[t]!.replace(" (expense and card)", ""), current: v.type === t }))} />
        {v.period === "custom" && (
          <Card className="!p-4">
            <form method="get" className="flex flex-wrap items-end gap-3" aria-label="Custom period">
              {Object.entries(sp).filter(([k]) => !["from", "to", "page"].includes(k)).map(([k, val]) => <input key={k} type="hidden" name={k} value={Array.isArray(val) ? val[0] : val} />)}
              <label className="min-w-0 text-sm text-muted">From<input type="date" name="from" defaultValue={v.window[0]} className={field} /></label>
              <label className="min-w-0 text-sm text-muted">To<input type="date" name="to" defaultValue={v.window[1]} className={field} /></label>
              <button className="min-h-11 cursor-pointer rounded-full bg-primary px-5 font-semibold text-on-primary">Show</button>
            </form>
          </Card>
        )}
      </div>

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-12">
        <Card className="flex flex-col xl:col-span-5">
          <h2 className="text-sm font-medium text-muted">{TYPE_LABELS[v.type]} · {windowText}{v.unified ? `, all in ${cur}` : ""}</h2>
          <p className="mt-1 text-4xl font-bold tracking-tight sm:text-5xl"><Money amount={s.total} currency={cur} /></p>
          <div className="mt-4 grid grid-cols-2 gap-2 text-sm">
            <div className="rounded-2xl bg-[color-mix(in_srgb,var(--text)_5%,transparent)] px-3 py-2">
              <p className="text-xs text-muted">Transactions</p><p className="font-semibold">{s.transactionCount.toLocaleString("en-IN")}</p>
            </div>
            <div className="rounded-2xl bg-[color-mix(in_srgb,var(--text)_5%,transparent)] px-3 py-2">
              <p className="text-xs text-muted">Average</p><p className="font-semibold">{s.transactionCount > 0 ? <Money amount={s.average} currency={cur} /> : "–"}</p>
            </div>
          </div>
          {!s.refundNettedFromTotal.isZero() && (
            <p className="mt-3 text-sm text-muted">Refunds of <Money amount={s.refundNettedFromTotal} currency={cur} /> are taken off the total, so the categories add up to more.</p>
          )}
          {v.leftOut.length > 0 && <p className="mt-2 text-sm text-muted">Left out for lack of a rate to {cur}: {v.leftOut.join(", ")}.</p>}
          {v.category && (
            <p className="mt-3 flex flex-wrap items-center gap-2 text-sm">
              <span className="rounded-full bg-[color-mix(in_srgb,var(--primary)_16%,transparent)] px-3 py-1 font-medium">{v.category}</span>
              <Link href={href({ category: null })} className="text-primary hover:underline">Show every category</Link>
            </p>
          )}
        </Card>

        <Card className="xl:col-span-7">
          <CardHead title="Trend" />
          {s.transactionCount === 0 ? <p className="text-muted">No {view} in this period.</p> : (
            <BarChart title={`${TYPE_LABELS[v.type]} by ${v.bucket.toLowerCase()}, ${windowText}`} head={[v.bucket === "DAY" ? "Day" : v.bucket === "MONTH" ? "Month" : "Year", "Amount"]}
              color={color} axis={hidden ? null : { currency: cur }} points={v.trend.map((p) => ({ label: bucketLabel(p.date), value: Number(p.amount.toFixed()), text: money(p.amount) }))} />
          )}
        </Card>

        {s.transactionCount === 0 ? (
          <Card className="text-muted xl:col-span-12">No {view} in this period. Try another period, type or currency.</Card>
        ) : (
          <>
            <Card className="xl:col-span-6">
              <CardHead title="Categories" />
              <div className="flex flex-col gap-5">
                <Donut title={`${TYPE_LABELS[v.type]} by category`} center={`${s.categories.length} ${s.categories.length === 1 ? "category" : "categories"}`}
                  slices={s.categories.map((c) => ({ label: c.name, value: Number(c.amount.toFixed()), text: money(c.amount), color: colorOf(v.categoryAvatars[c.name]) }))} />
                <ul className="min-w-0 flex-1">
                  {s.categories.map((c) => (
                    <li key={c.name}>
                      <Link href={href({ category: c.name })} className={rowLink}>
                        <Avatar avatar={v.categoryAvatars[c.name]!} />
                        <span className="min-w-0 flex-1">
                          <span className="block truncate font-medium">{c.name}</span>
                          <span className="mt-1 flex items-center gap-2 text-xs text-muted">
                            <span className="h-1.5 w-16 overflow-hidden rounded-full bg-[color-mix(in_srgb,var(--text)_10%,transparent)]">
                              <span className="block h-full rounded-full" style={{ width: `${Math.max(2, Math.min(100, c.percentage))}%`, background: colorOf(v.categoryAvatars[c.name]) }} />
                            </span>
                            {c.percentage.toFixed(1)}% · {c.transactionCount}
                          </span>
                        </span>
                        <Money amount={c.amount} currency={cur} className="shrink-0 font-semibold" />
                      </Link>
                    </li>
                  ))}
                </ul>
              </div>
            </Card>
            <Card className="xl:col-span-6">
              <CardHead title="Top merchants" />
              <ol>
                {s.merchants.map((m) => (
                  <li key={m.name} className="-mx-2 flex min-h-16 items-center gap-3 px-2 py-2">
                    <Avatar avatar={v.merchantAvatars[m.name]!} />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-medium">{m.name}</span>
                      <span className="block text-xs text-muted">{m.transactionCount} {m.transactionCount === 1 ? "time" : "times"}{m.isSubscription ? " · recurring" : ""}</span>
                    </span>
                    <Money amount={m.amount} currency={cur} className="shrink-0 font-semibold" />
                  </li>
                ))}
              </ol>
            </Card>

            <Card className="xl:col-span-12">
              <CardHead title="By day" />
              <Heatmap title={`${TYPE_LABELS[v.type]} per day, ${windowText}; days with none are left out`}
                color={v.type === "INCOME" ? "var(--income)" : "var(--expense)"}
                days={v.days.map((d) => ({ date: d.date, weekday: dayOfWeek(d.date), label: formatDay(d.date), value: Number(d.amount.toFixed()), text: money(d.amount) }))} />
            </Card>
          </>
        )}
      </div>
    </>
  );
}
