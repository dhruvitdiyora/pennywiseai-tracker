import Link from "next/link";
import { asOfText } from "@/components/AsOf";
import { Balances, Faces, PeopleTabs, rowLink } from "@/components/People";
import { Empty, NoData } from "@/components/states";
import { Card, PageHeader } from "@/components/ui";
import { groupsList, sides } from "@/core/people";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { peopleData } from "@/server/queries/people";
import { requireUser } from "@/server/session";

export const metadata = { title: "Split groups · Kharcha Paani" };

export default async function GroupsPage() {
  const user = await requireUser();
  await amountsHidden();
  const view = await peopleData(await getDb(), user.id);
  if (!view) return (<><PageHeader title="People" /><NoData /></>);
  const groups = groupsList(view.data);
  return (
    <>
      <PageHeader title="People" sub={`${asOfText(view.base.backupCreated)} · split groups and what is open with them`} />
      <PeopleTabs current="groups" />
      {groups.length === 0 ? <Empty>No split groups yet. Make one on your phone (Loans → Split groups) and it shows here.</Empty> : (
        <Card className="max-w-3xl">
          <h2 className="text-lg font-semibold">Split groups <span className="text-sm font-normal text-muted">{groups.length}</span></h2>
          <ul className="mt-2">
            {groups.map((g) => {
              const { owesYou, youOwe } = sides(g.net);
              return (
                <li key={g.id}>
                  <Link href={`/people/groups/${g.id}`} className={rowLink}>
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-medium">{g.name}</span>
                      <span className="mt-1 flex items-center gap-2 text-sm text-muted">
                        <Faces names={g.members.map((m) => m.name)} />
                        {g.members.length} {g.members.length === 1 ? "person" : "people"}
                      </span>
                    </span>
                    <Balances owesYou={owesYou} youOwe={youOwe} className="shrink-0 text-right" />
                  </Link>
                </li>
              );
            })}
          </ul>
        </Card>
      )}
    </>
  );
}
