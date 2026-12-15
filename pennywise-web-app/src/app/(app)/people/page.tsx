import Link from "next/link";
import { asOfText } from "@/components/AsOf";
import { Segments } from "@/components/Chips";
import { hrefWith } from "@/components/format";
import { Icon } from "@/components/icons";
import { Money } from "@/components/money";
import { Balances, OwedTiles, PersonAvatar, rowLink } from "@/components/People";
import { Empty, NoData } from "@/components/states";
import { Card, PageHeader, Pill, RowBody, rowClass } from "@/components/ui";
import { groupsList, peopleList, summarize } from "@/core/people";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { peopleData } from "@/server/queries/people";
import { requireUser } from "@/server/session";

export const metadata = { title: "People · Kharcha Paani" };
const BACK = { href: "/", label: "Home", inRail: true };

const SHOW = { all: "All", owed: "Owed to you", owe: "You owe", settled: "Settled" } as const;
type Show = keyof typeof SHOW;

export default async function PeoplePage({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const user = await requireUser();
  const sp = await searchParams;
  await amountsHidden();
  const view = await peopleData(await getDb(), user.id);
  if (!view) return (<><PageHeader title="People" back={BACK} /><NoData /></>);
  const people = peopleList(view.data);
  const groups = groupsList(view.data);
  const all = summarize(view.data.loans);
  const show: Show = typeof sp.show === "string" && sp.show in SHOW ? sp.show as Show : "all";
  const q = typeof sp.q === "string" ? sp.q.trim().slice(0, 100) : "";
  const listed = people.filter((p) => (show === "all" || (show === "owed" ? p.owesYou.size > 0 : show === "owe" ? p.youOwe.size > 0 : p.open === 0))
    && p.name.toLowerCase().includes(q.toLowerCase()));
  const net = [...all.net];
  const oneWay = net.length > 0 && net.every(([, a]) => a.isPositive()) ? "Owed to you" : net.length > 0 && net.every(([, a]) => a.isNegative()) ? "You owe" : null;
  const asOf = asOfText(view.base);
  return (
    <>
      <PageHeader title="People" back={BACK} />
      {people.length === 0 ? <Empty>No loans or split bills yet. Lend, borrow or split a bill on your phone and it shows here.</Empty> : (
        <div className="grid grid-cols-1 items-start gap-x-6 gap-y-4 xl:grid-cols-12">
          <div className="space-y-3 xl:sticky xl:top-16 xl:col-span-5">
            <Card>
              <div className="flex min-h-7 items-center justify-between gap-3">
                <h2 className="font-semibold">Net balance</h2>
                {oneWay && <span className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold before:size-1.5 before:rounded-full before:bg-current ${oneWay === "You owe" ? "bg-[color-mix(in_srgb,var(--credit)_18%,transparent)] text-credit" : "bg-[color-mix(in_srgb,var(--income)_18%,transparent)] text-income"}`}>{oneWay}</span>}
              </div>
              <div className="mb-4">
                {net.length === 0 ? <p className="rounded-type text-2xl leading-10 font-bold">Settled up</p> : net.map(([c, a], i) => (
                  <p key={c} className={`${a.isNegative() ? "text-credit" : "text-income"} ${i === 0 ? "rounded-type text-[clamp(26px,8.5vw,36px)] leading-12 font-bold" : "text-lg font-semibold"}`}>
                    <Money amount={a.abs()} currency={c} fit={i === 0 ? 14 : 20} />{!oneWay && <span className="ml-2 text-xs font-medium text-muted">{a.isNegative() ? "you owe" : "owed to you"}</span>}
                  </p>
                ))}
              </div>
              <OwedTiles owesYou={all.owesYou} youOwe={all.youOwe} people={people} />
            </Card>
            <div className="rows"><Link href="/people/groups" className={rowClass}><RowBody icon="people" hue="indigo" title="Split groups" sub={groups.length === 0 ? "None yet" : `${groups.length} ${groups.length === 1 ? "group" : "groups"}`} /></Link></div>
          </div>

          <div className="min-w-0 space-y-3 xl:col-span-7">
            <Segments label="Show" items={(Object.keys(SHOW) as Show[]).map((k) => ({ href: hrefWith("/people", sp, { show: k === "all" ? null : k }), text: SHOW[k], current: show === k }))} />
            <form method="get" role="search" className="relative">
              {show !== "all" && <input type="hidden" name="show" value={show} />}
              <span className="pointer-events-none absolute inset-y-0 left-4 grid place-items-center text-muted"><Icon name="search" className="size-6" /></span>
              <input type="search" name="q" defaultValue={q} placeholder="Search people" aria-label="Search people" enterKeyHint="search" className="block min-h-14 w-full min-w-0 appearance-none rounded-full bg-card pr-5 pl-13 text-base outline-offset-0 placeholder:text-muted" />
            </form>
            {listed.length === 0 ? <Empty>{q ? `Nobody called “${q}” here.` : "Nobody here."}</Empty> : (
              <ul className="rows" aria-label={SHOW[show]}>
                {listed.map((p) => (
                  <li key={p.key}>
                    <Link href={`/people/${encodeURIComponent(p.key)}`} className={rowLink}>
                      <PersonAvatar name={p.name} />
                      <span className="min-w-0 flex-1">
                        <span className="block font-medium break-words">{p.name}</span>
                        <Pill>{p.open > 0 ? `${p.open} open ${p.open === 1 ? "loan" : "loans"}` : p.loans.length > 0 ? "All settled" : "No loans yet"}</Pill>
                      </span>
                      <Balances owesYou={p.owesYou} youOwe={p.youOwe} className="shrink-0 text-right" />
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      )}
      {asOf && <p className="mt-5 text-center text-xs text-muted">{asOf}</p>}
    </>
  );
}
