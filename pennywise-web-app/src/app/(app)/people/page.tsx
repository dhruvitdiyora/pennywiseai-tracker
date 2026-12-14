import Link from "next/link";
import { asOfText, subline } from "@/components/AsOf";
import { Balances, PeopleTabs, PersonAvatar, rowLink } from "@/components/People";
import { Empty, NoData } from "@/components/states";
import { Card, PageHeader, Pill } from "@/components/ui";
import { peopleList } from "@/core/people";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { peopleData } from "@/server/queries/people";
import { requireUser } from "@/server/session";

export const metadata = { title: "People · Kharcha Paani" };


export default async function PeoplePage() {
  const user = await requireUser();
  await amountsHidden();
  const view = await peopleData(await getDb(), user.id);
  if (!view) return (<><PageHeader title="People" /><NoData /></>);
  const people = peopleList(view.data);
  const open = people.filter((p) => p.open > 0);
  const rest = people.filter((p) => p.open === 0);
  const Row = ({ p }: { p: (typeof people)[number] }) => (
    <li>
      <Link href={`/people/${encodeURIComponent(p.key)}`} className={rowLink}>
        <PersonAvatar name={p.name} />
        <span className="min-w-0 flex-1">
          <span className="block truncate font-medium">{p.name}</span>
          <span className="block text-sm text-muted">
            {p.open > 0 ? `${p.open} open ${p.open === 1 ? "loan" : "loans"}` : p.loans.length > 0 ? "All settled" : "No loans yet"}
          </span>
        </span>
        <Balances owesYou={p.owesYou} youOwe={p.youOwe} className="shrink-0 text-right" />
      </Link>
    </li>
  );
  return (
    <>
      <PageHeader title="People" sub={subline(asOfText(view.base), `who owes whom, per currency`)} />
      <PeopleTabs current="people" />
      {people.length === 0 ? <Empty>No loans or split bills yet. Lend, borrow or split a bill on your phone and it shows here.</Empty> : (
        <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
          {open.length > 0 && (
            <Card>
              <h2 className="text-lg font-semibold">Open <span className="text-sm font-normal text-muted">{open.length}</span></h2>
              <ul className="mt-2">{open.map((p) => <Row key={p.key} p={p} />)}</ul>
            </Card>
          )}
          {rest.length > 0 && (
            <Card>
              <h2 className="text-lg font-semibold">Settled up <span className="text-sm font-normal text-muted">{rest.length}</span></h2>
              <p className="text-sm text-muted">Nothing open with them. <Pill>Kept for history</Pill></p>
              <ul className="mt-2">{rest.map((p) => <Row key={p.key} p={p} />)}</ul>
            </Card>
          )}
        </div>
      )}
    </>
  );
}
