import { AsOf } from "@/components/AsOf";
import { AccountRow } from "@/components/AccountRow";
import { Money } from "@/components/money";
import { Empty, NoData } from "@/components/states";
import { Card, Title } from "@/components/ui";
import { getDb } from "@/server/db";
import { type AccountItem, accountsView } from "@/server/queries/accounts";
import { amountsHidden } from "@/server/privacy";
import { requireOwner } from "@/server/session";

export const metadata = { title: "Accounts · PennyWise" };

function Section({ title, note, accounts }: { title: string; note?: string; accounts: AccountItem[] }) {
  if (accounts.length === 0) return null;
  return (
    <Card className="mb-4">
      <h2 className="text-lg font-semibold">{title} <span className="text-sm font-normal text-muted">({accounts.length})</span></h2>
      {note && <p className="text-sm text-muted">{note}</p>}
      <ul className="mt-2 divide-y divide-line">{accounts.map((a) => <AccountRow key={a.key} a={a} />)}</ul>
    </Card>
  );
}

export default async function AccountsPage() {
  await requireOwner();
  await amountsHidden();
  const view = await accountsView(await getDb());
  if (!view) return (<><Title>Accounts</Title><NoData /></>);
  return (
    <>
      <Title>Accounts</Title>
      <AsOf created={view.base.backupCreated} />
      {view.count === 0 ? <Empty>This backup has no accounts.</Empty> : (
        <>
          {view.totals.length > 0 && (
            <Card className="mb-4">
              <h2 className="mb-2 text-lg font-semibold">Net worth</h2>
              <p className="mb-3 text-sm text-muted">Each currency on its own; every profile.</p>
              <ul className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                {view.totals.map((t) => (
                  <li key={t.currency} className="rounded-2xl bg-high p-4">
                    <p className="text-2xl font-bold"><Money amount={t.net} currency={t.currency} /></p>
                    <p className="text-sm text-muted">
                      Held <Money amount={t.assets} currency={t.currency} />
                      {!t.cards.isZero() && <> · cards <Money amount={t.cards} currency={t.currency} /></>}
                      {!t.loans.isZero() && <> · loans <Money amount={t.loans} currency={t.currency} /></>}
                      {!t.receivables.isZero() && <> · lent <Money amount={t.receivables} currency={t.currency} /></>}
                      {!t.payables.isZero() && <> · borrowed <Money amount={t.payables} currency={t.currency} /></>}
                    </p>
                  </li>
                ))}
              </ul>
            </Card>
          )}
          {view.sections.map((s) => <Section key={s.title} title={s.title} accounts={s.accounts} />)}
          <Section title="Not counted" note="Left out of net worth on the phone." accounts={view.notCounted} />
          <Section title="Not tracked" note="Ignored on the phone: their transactions aren't counted." accounts={view.ignored} />
          <Section title="Archived" note="Closed accounts, out of net worth." accounts={view.archived} />
        </>
      )}
    </>
  );
}
