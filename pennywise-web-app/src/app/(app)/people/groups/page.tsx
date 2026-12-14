import Link from "next/link";
import { asOfText } from "@/components/AsOf";
import { Balances, Faces, rowLink } from "@/components/People";
import { Empty, NoData } from "@/components/states";
import { PageHeader } from "@/components/ui";
import { groupsList, sides } from "@/core/people";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { peopleData } from "@/server/queries/people";
import { requireUser } from "@/server/session";

export const metadata = { title: "Split groups · Kharcha Paani" };
const BACK = { href: "/people", label: "People" };

export default async function GroupsPage() {
  const user = await requireUser();
  await amountsHidden();
  const view = await peopleData(await getDb(), user.id);
  if (!view) return (<><PageHeader title="Split groups" back={BACK} /><NoData /></>);
  const groups = groupsList(view.data);
  const asOf = asOfText(view.base);
  return (
    <>
      <PageHeader title="Split groups" back={BACK} />
      {groups.length === 0 ? <Empty>No split groups yet. Make one on your phone (Loans → Split groups) and it shows here.</Empty> : (
        <ul className="rows max-w-3xl">
          {groups.map((g) => (
            <li key={g.id}>
              <Link href={`/people/groups/${g.id}`} className={`${rowLink} px-4`}>
                <span className="min-w-0 flex-1">
                  <span className="block font-medium break-words">{g.name}</span>
                  <span className="mt-1.5 flex flex-wrap items-center gap-2 text-sm text-muted">
                    <Faces names={g.members.map((m) => m.name)} size={28} />
                    {g.members.length} {g.members.length === 1 ? "person" : "people"}
                  </span>
                </span>
                <Balances {...sides(g.net)} className="shrink-0 text-right" />
              </Link>
            </li>
          ))}
        </ul>
      )}
      {asOf && <p className="mt-5 max-w-3xl text-center text-xs text-muted">{asOf}</p>}
    </>
  );
}
