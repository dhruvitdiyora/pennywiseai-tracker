import Link from "next/link";
import { asOfText } from "@/components/AsOf";
import { Avatar } from "@/components/Avatar";
import { ActivityGrid } from "@/components/charts";
import { LineChart } from "@/components/plot";
import { Segments } from "@/components/Chips";
import { HomeHeader } from "@/components/HomeHeader";
import { Icon, type IconName } from "@/components/icons";
import { Menu } from "@/components/Menu";
import { Money, formatMoney } from "@/components/money";
import { InstallApp } from "@/components/InstallApp";
import { Balances, Faces, OwedTiles } from "@/components/People";
import { Spark } from "@/components/Spark";
import { NoData } from "@/components/states";
import { AddAccount } from "@/components/AddAccount";
import { TxList } from "@/components/TxList";
import { Card, MoreLink, SectionHead, Tile, buttonClass } from "@/components/ui";
import { formatDay, formatMonth, formatShortDay, hrefWith } from "@/components/format";
import { dayBefore, netWorthChange } from "@/core/home";
import { dayOfWeek, plusDays } from "@/core/dates";
import { initials } from "@/core/icons";
import { groupsList, peopleList, sides, summarize } from "@/core/people";
import { getDb } from "@/server/db";
import { analyticsView } from "@/server/queries/analytics";
import { homeView } from "@/server/queries/home";
import { peopleData } from "@/server/queries/people";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";

export const metadata = { title: "Home · Kharcha Paani" };

const RANGE_LABELS = { "6m": "6M", "1y": "1Y", all: "All" } as const;
const RANGE_NAMES = { "6m": "6 months", "1y": "1 year", all: "all time" } as const;
const KIND_LABELS = { ASSETS: "Balance", CARDS: "Credit card, outstanding", LOANS: "Loan, owed" } as const;
const ACTIVITY_WEEKS = 18;

/** One of Home's four shortcuts: a square tile with its name under it. */
function Shortcut({ href, icon, label }: { href: string; icon: IconName; label: string }) {
  return (
    <Link href={href} className="group flex min-w-0 flex-col items-center gap-2 rounded-[20px] text-sm font-medium">
      <span className="press grid size-16 place-items-center rounded-[22px] bg-card group-active:scale-95"><Icon name={icon} className="size-6" /></span>
      {label}
    </Link>
  );
}

export default async function Home({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const user = await requireUser();
  const sp = await searchParams;
  const hidden = await amountsHidden();
  const db = await getDb();
  const v = await homeView(db, user.id, sp);
  const name = user.name || user.email.split("@")[0]!;
  const header = { name, avatar: initials(name), hidden, admin: user.role === "admin" };
  if (!v) return (<><HomeHeader {...header} /><NoData /><InstallApp className="mt-4 max-w-4xl" /></>);
  const href = (changes: Record<string, string | null>) => hrefWith("/", sp, changes);
  const cur = v.currency;
  const nw = v.netWorth;
  const f = v.figures;
  const [people, activity] = await Promise.all([
    peopleData(db, user.id),
    // Analytics' own daily spending, for the last weeks up to today, in this currency and profile.
    analyticsView(db, user.id, {
      period: "custom", from: plusDays(v.base.today, -(7 * ACTIVITY_WEEKS - 8) - dayOfWeek(v.base.today)), to: v.base.today,
      cur, unified: v.unified ? "1" : "0", profile: v.profile == null ? "all" : String(v.profile),
    }),
  ]);
  const owed = people ? summarize(people.data.loans) : null;
  const everyone = people ? peopleList(people.data) : [];
  const groups = people ? groupsList(people.data) : [];
  const leftOut = [...new Set([...f.leftOut, ...nw.leftOut.keys()])];
  const profileName = v.profile == null ? "All" : v.profiles.find((p) => p.id === v.profile)?.name ?? "All";
  const spentMore = f.change.isPositive() && !f.change.isZero();
  const grown = nw.total == null ? null : netWorthChange(nw.total, v.trend.find((p) => p.date === dayBefore(v.cycle[0]))?.net);
  const asOf = asOfText(v.base);
  const empty = v.recent.length === 0;

  return (
    <>
      <HomeHeader {...header}>
        <div className="mb-3 flex flex-wrap gap-2">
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
        </div>
      </HomeHeader>

      {/* Two columns on a wide screen; one on a phone, in the app's order. */}
      <div className="grid grid-cols-1 items-start gap-x-6 gap-y-4 xl:grid-cols-12">
        <div className="contents min-w-0 xl:col-span-7 xl:block xl:space-y-5">
          {empty && (
            <Card>
              <h2 className="text-lg font-semibold">Add your first expense</h2>
              <p className="mt-1 mb-4 text-sm text-muted">Add an account too if you want its balance kept for you. You can also leave accounts out and only note what you spend.</p>
              <div className="flex flex-wrap gap-2">
                <Link href="/transactions/new" className={buttonClass()}><Icon name="plus" />Add transaction</Link>
                <AddAccount currency={cur} tone="plain" />
              </div>
            </Card>
          )}

          <section aria-label="Net worth" className="glass rounded-[28px]">
            <details className="fold wide-open group">
              <summary className="relative block rounded-[28px] px-5 pt-4 pb-7">
                <span className="flex items-center justify-between gap-4">
                  <span className="min-w-0">
                    <span className="block text-sm font-medium">Net worth{v.unified ? `, all in ${cur}` : ""}</span>
                    {nw.total == null ? <span className="mt-1 block text-sm text-muted">No accounts counted.</span>
                      : <span className="rounded-type block text-[clamp(24px,7.2vw,28px)] leading-9 font-bold"><Money amount={nw.total} currency={cur} fit={15} /></span>}
                    {grown != null && (
                      <span className="flex items-center text-sm text-muted">
                        <Icon name={grown >= 0 ? "up" : "down"} className={`-ml-1 size-5 ${grown >= 0 ? "text-income" : "text-expense"}`} />
                        {hidden ? "••••" : `${grown >= 0 ? "+" : "−"}${Math.abs(grown)}% this month`}
                      </span>
                    )}
                  </span>
                  {!hidden && <Spark values={v.trend.map((p) => Number(p.net.toFixed()))} className="h-11 w-24 shrink-0 group-open:opacity-0 max-[359px]:hidden sm:w-40 xl:hidden" />}
                </span>
                <span aria-hidden="true" className="absolute bottom-1.5 left-1/2 -translate-x-1/2 text-muted transition-transform group-open:rotate-180 xl:hidden"><Icon name="chevron" className="size-6" /></span>
              </summary>
              <div className="px-5 pb-5">
                {v.trend.length === 0 ? <p className="text-sm text-muted">Not enough balance history for a trend yet.</p> : (
                  <>
                    <div className="mb-3"><Segments label="Trend period" items={(Object.keys(RANGE_LABELS) as (keyof typeof RANGE_LABELS)[]).map((r) => ({ href: href({ range: r }), text: RANGE_LABELS[r], name: RANGE_NAMES[r], current: v.range === r }))} /></div>
                    <LineChart title={`Net worth in ${cur}, ${v.trendDaily ? `last ${v.trend.length - 1} days` : RANGE_NAMES[v.range]}`} head={["Date", "Net worth"]}
                      axis={hidden ? null : { currency: cur }} note={v.trendDaily ? `Last ${v.trend.length - 1} days, a point a day while the history is short` : undefined}
                      points={v.trend.map((p) => ({ label: v.trendDaily || p.date === v.base.today ? formatShortDay(p.date) : formatMonth(p.date), value: Number(p.net.toFixed()), text: formatMoney(hidden, p.net, cur) }))} />
                  </>
                )}
                {nw.detail && (
                  <dl className="mt-4 border-t border-line/60 text-sm *:flex *:min-h-11 *:items-center *:justify-between *:gap-3 *:border-b *:border-line/60">
                    <div><dt>Held</dt><dd className="font-semibold"><Money amount={nw.detail.assets} currency={cur} /></dd></div>
                    {!nw.detail.cards.isZero() && <div><dt>Cards owed</dt><dd className="font-semibold"><Money amount={nw.detail.cards} currency={cur} tone="CREDIT" /></dd></div>}
                    {!nw.detail.loans.isZero() && <div><dt>Loans owed</dt><dd className="font-semibold"><Money amount={nw.detail.loans} currency={cur} tone="LOAN" /></dd></div>}
                    {!nw.detail.receivables.isZero() && <div><dt>Lent</dt><dd className="font-semibold"><Money amount={nw.detail.receivables} currency={cur} /></dd></div>}
                    {!nw.detail.payables.isZero() && <div><dt>Borrowed</dt><dd className="font-semibold"><Money amount={nw.detail.payables} currency={cur} /></dd></div>}
                  </dl>
                )}
                {nw.others.length > 0 && (
                  <div className="mt-3 text-sm text-muted">
                    <p>Also, each on its own:</p>
                    <p className="flex flex-wrap gap-x-4">{nw.others.map((t) => <Link key={t.currency} className="inline-flex min-h-11 items-center font-semibold text-text underline decoration-outline underline-offset-4" href={href({ cur: t.currency })}><Money amount={t.net} currency={t.currency} /></Link>)}</p>
                  </div>
                )}
                {nw.leftOut.size > 0 && (
                  <p className="mt-3 text-sm text-muted">Left out, no rate to {cur}: {[...nw.leftOut].map(([c, a], i) => <span key={c}>{i > 0 && " · "}<Money amount={a} currency={c} /></span>)}</p>
                )}
              </div>
            </details>
          </section>

          <nav aria-label="Shortcuts" className="grid grid-cols-4 gap-2 py-2 xl:hidden">
            <Shortcut href="/transactions/new" icon="plus" label="Add" />
            <Shortcut href="/transactions?period=all&category=Others" icon="grid" label="Unsorted" />
            <Shortcut href="/transactions?period=all" icon="search" label="Search" />
            <Shortcut href="/people" icon="people" label="People" />
          </nav>

          <section>
            <SectionHead title="This cycle"><span className="text-sm text-muted">{formatShortDay(v.cycle[0])} – {formatShortDay(v.cycle[1])}</span></SectionHead>
            <dl className="totals trio">
              <Tile icon="income" label="Income" tone="text-income"><Money amount={f.income} currency={cur} tone="INCOME" fit={10} /></Tile>
              <Tile icon="expense" label="Spent" tone="text-expense"><Money amount={f.spent} currency={cur} tone="EXPENSE" fit={10} /></Tile>
              <Tile icon="net" label="Net" tone={f.net.isNegative() ? "text-expense" : "text-income"}><Money amount={f.net} currency={cur} tone={f.net.isNegative() ? "EXPENSE" : "INCOME"} sign={f.net.gt(0) ? "+" : ""} fit={10} /></Tile>
            </dl>
            <p className="mt-2 flex items-start gap-1 px-3 text-sm text-muted">
              {f.change.isZero() ? "Spent the same as at this point last cycle." : (
                <>
                  <Icon name={spentMore ? "up" : "down"} className={spentMore ? "text-expense" : "text-income"} />
                  <span>
                    <Money amount={f.change.abs()} currency={cur} className="font-semibold text-text" />{f.changePercent != null && !hidden && ` (${Math.abs(f.changePercent)}%)`} {spentMore ? "more" : "less"} spent than at this point last cycle, when it was <Money amount={f.lastSamePoint} currency={cur} />
                  </span>
                </>
              )}
            </p>
            {leftOut.length > 0 && <p className="mt-1 px-4 text-sm text-muted">Left out for lack of a rate to {cur}: {leftOut.join(", ")}.</p>}
          </section>

          <section className="order-2 min-w-0">
            <SectionHead title="Accounts"><MoreLink href="/accounts">View all</MoreLink></SectionHead>
            {v.accounts.length === 0 ? <Card className="text-sm text-muted">No accounts counted in net worth.</Card> : (
              <ul data-scroll-x className="scroll-x -mx-4 flex snap-x snap-mandatory scroll-px-4 gap-3 px-4 pb-1 xl:mx-0 xl:px-0">
                {v.accounts.map((a) => (
                  <li key={a.key} className="w-[86%] max-w-80 shrink-0 snap-start only:w-full only:max-w-none">
                    <Link href={`/accounts/${encodeURIComponent(a.key)}`} className="press flex h-42 flex-col justify-between rounded-[28px] bg-card p-4">
                      <Avatar avatar={a.avatar} />
                      <span className="flex items-end justify-between gap-2">
                        <span className="min-w-0">
                          <span className="block truncate text-sm font-semibold text-muted">{a.label}</span>
                          <span className="block text-2xl leading-8 font-bold"><Money amount={a.balance} currency={a.currency} tone={a.kind === "CARDS" ? "CREDIT" : a.kind === "LOANS" ? "LOAN" : undefined} fit={12} /></span>
                          <span className="block truncate text-xs font-medium text-muted">{KIND_LABELS[a.kind]}</span>
                        </span>
                        <span className="inline-flex min-h-9 shrink-0 items-center rounded-[14px] border border-line pr-1.5 pl-3 text-sm font-semibold max-[359px]:hidden">View details<Icon name="chevronRight" /></span>
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </section>

          {groups.length > 0 && (
            <section className="order-4 min-w-0">
              <SectionHead title="Groups"><MoreLink href="/people/groups">View all</MoreLink></SectionHead>
              <ul data-scroll-x className="scroll-x -mx-4 flex scroll-px-4 gap-2 px-4 pb-1 xl:mx-0 xl:px-0">
                {groups.map((g) => (
                  <li key={g.id} className="w-52 shrink-0 only:w-full">
                    <Link href={`/people/groups/${g.id}`} className="press flex h-full min-h-32 flex-col justify-between gap-3 rounded-[28px] bg-card p-4">
                      <span className="flex items-center gap-3">
                        <Avatar avatar={initials(g.name)} size={44} />
                        <span className="min-w-0"><span className="block truncate font-medium">{g.name}</span><span className="block text-xs text-muted">{g.members.length} {g.members.length === 1 ? "person" : "people"}</span></span>
                      </span>
                      <span className="flex items-end justify-between gap-2"><Balances {...sides(g.net)} /><Faces names={g.members.map((m) => m.name)} size={26} /></span>
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
          )}
        </div>

        <div className="contents min-w-0 xl:col-span-5 xl:block xl:space-y-5">
          <section className="order-1 min-w-0">
            <SectionHead title="Recent">
              <Link href="/transactions?period=all" className="tap -mr-3 inline-flex min-h-11 items-center gap-1.5 rounded-full px-3 text-sm font-semibold"><Icon name="search" />Search</Link>
            </SectionHead>
            {empty ? <Card className="text-sm text-muted">No transactions yet.</Card> : (
              <>
                <TxList rows={v.recent.slice(0, 5)} label="Recent transactions" />
                <p className="mt-2 text-center"><Link href={v.profile == null ? "/transactions?profile=all" : `/transactions?profile=${v.profile}`} className="press inline-flex min-h-11 items-center rounded-full bg-card px-5 text-sm">View all</Link></p>
              </>
            )}
          </section>

          {owed && owed.open > 0 && (
            <section className="order-3">
              <SectionHead title="People"><MoreLink href="/people">View all</MoreLink></SectionHead>
              <Link href="/people" aria-label="Who owes whom" className="press block rounded-[28px]"><OwedTiles owesYou={owed.owesYou} youOwe={owed.youOwe} people={everyone} /></Link>
            </section>
          )}

          {activity && activity.summary.transactionCount > 0 && (
            <Card className="order-5">
              <h2 className="mb-3 font-semibold">Activity</h2>
              <ActivityGrid title={`Spending a day in ${cur}, the last ${ACTIVITY_WEEKS} weeks`}
                days={activity.days.map((d) => ({ date: d.date, weekday: dayOfWeek(d.date), label: formatDay(d.date), value: Number(d.amount.toFixed()), text: formatMoney(hidden, d.amount, cur) }))} />
            </Card>
          )}
        </div>
      </div>
      {asOf && <p className="mt-5 text-center text-xs text-muted">{asOf}</p>}
      <InstallApp className="mt-4 xl:hidden" />
    </>
  );
}
