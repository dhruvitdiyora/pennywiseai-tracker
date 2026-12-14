import { asOfText } from "@/components/AsOf";
import { AddAccount } from "@/components/AddAccount";
import { AccountRow } from "@/components/AccountRow";
import { Money } from "@/components/money";
import { Empty, NoData } from "@/components/states";
import { Card, PageHeader, Tile } from "@/components/ui";
import { getDb } from "@/server/db";
import { type AccountItem, accountsView } from "@/server/queries/accounts";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";

export const metadata = { title: "Accounts · Kharcha Paani" };

function Section({ title, note, accounts }: { title: string; note?: string; accounts: AccountItem[] }) {
  if (accounts.length === 0) return null;
  return (
    <Card className="mb-4 break-inside-avoid">
      <h2 className="text-lg font-semibold">{title} <span className="text-sm font-normal text-muted">{accounts.length}</span></h2>
      {note && <p className="text-sm text-muted">{note}</p>}
      <ul className="mt-2">{accounts.map((a) => <AccountRow key={a.key} a={a} />)}</ul>
    </Card>
  );
}

export default async function AccountsPage() {
  const user = await requireUser();
  await amountsHidden();
  const view = await accountsView(await getDb(), user.id);
  if (!view) return (<><PageHeader title="Accounts" /><NoData /></>);
  return (
    <>
      <PageHeader title="Accounts" sub={`${asOfText(view.base.backupCreated)} · ${view.count} ${view.count === 1 ? "account" : "accounts"}`}>
        <AddAccount currency={view.base.settings.baseCurrency} />
      </PageHeader>
      {view.count === 0 ? <Empty>No accounts yet. Add one to keep its balance here.</Empty> : (
        <>
          {view.totals.length > 0 && (
            <div className="mb-4 grid grid-cols-1 gap-4 lg:grid-cols-2">
              {view.totals.map((t) => (
                <Card key={t.currency}>
                  <h2 className="text-sm font-medium text-muted">Net worth in {t.currency} <span className="font-normal">· every profile</span></h2>
                  <p className="mt-1 text-3xl font-bold tracking-tight sm:text-4xl"><Money amount={t.net} currency={t.currency} /></p>
                  <div className="mt-4 grid grid-cols-[repeat(auto-fill,minmax(9rem,1fr))] gap-2 text-sm">
                    <Tile label="Held"><Money amount={t.assets} currency={t.currency} /></Tile>
                    {!t.cards.isZero() && <Tile label="Cards owed"><Money amount={t.cards} currency={t.currency} tone="CREDIT" /></Tile>}
                    {!t.loans.isZero() && <Tile label="Loans owed"><Money amount={t.loans} currency={t.currency} tone="LOAN" /></Tile>}
                    {!t.receivables.isZero() && <Tile label="Lent"><Money amount={t.receivables} currency={t.currency} /></Tile>}
                    {!t.payables.isZero() && <Tile label="Borrowed"><Money amount={t.payables} currency={t.currency} /></Tile>}
                  </div>
                </Card>
              ))}
            </div>
          )}
          <div className="gap-4 xl:columns-2">
            {view.sections.map((s) => <Section key={s.title} title={s.title} accounts={s.accounts} />)}
            <Section title="Not counted" note="Left out of net worth on the phone." accounts={view.notCounted} />
            <Section title="Not tracked" note="Ignored on the phone: their transactions aren't counted." accounts={view.ignored} />
            <Section title="Archived" note="Closed accounts, out of net worth." accounts={view.archived} />
          </div>
        </>
      )}
    </>
  );
}
