import { asOfText, subline } from "@/components/AsOf";
import { AddAccount } from "@/components/AddAccount";
import { AccountRow } from "@/components/AccountRow";
import { Icon } from "@/components/icons";
import { Money } from "@/components/money";
import { Empty, NoData } from "@/components/states";
import { PageHeader, SectionHead } from "@/components/ui";
import type { NetWorthTotal } from "@/core/networth";
import { getDb } from "@/server/db";
import { type AccountItem, accountsView } from "@/server/queries/accounts";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";

export const metadata = { title: "Accounts · Kharcha Paani" };

function Section({ title, note, accounts }: { title: string; note?: string; accounts: AccountItem[] }) {
  if (accounts.length === 0) return null;
  return (
    <section className="mb-4 break-inside-avoid">
      <SectionHead title={title} note={note}><span className="text-sm text-muted">{accounts.length}</span></SectionHead>
      <ul className="rows">{accounts.map((a) => <AccountRow key={a.key} a={a} />)}</ul>
    </section>
  );
}

/** Net worth in one currency, its parts folded under it. */
function Total({ t, open }: { t: NetWorthTotal; open: boolean }) {
  const part = (label: string, amount: NetWorthTotal["net"], tone?: string) => (
    <div className="flex min-h-11 items-center justify-between gap-3 border-t border-line/60 text-sm"><dt>{label}</dt><dd className="font-semibold"><Money amount={amount} currency={t.currency} tone={tone} /></dd></div>
  );
  return (
    <details open={open} className="fold group">
      <summary className={`tap flex items-center gap-3 px-4 -outline-offset-2 ${open ? "py-4" : "min-h-16 py-2"}`}>
        <span className="min-w-0 flex-1">
          <span className="block text-sm font-medium text-muted">{open ? `Net worth in ${t.currency}, every profile` : t.currency}</span>
          <span className={`rounded-type block font-bold ${open ? "text-[clamp(24px,7.6vw,30px)] leading-10" : "text-lg"}`}><Money amount={t.net} currency={t.currency} fit={16} /></span>
        </span>
        <Icon name="chevron" className="size-6 text-muted transition-transform group-open:rotate-180" />
      </summary>
      <dl className="px-4 pb-2">
        {part("Held", t.assets)}
        {!t.cards.isZero() && part("Cards owed", t.cards, "CREDIT")}
        {!t.loans.isZero() && part("Loans owed", t.loans, "LOAN")}
        {!t.receivables.isZero() && part("Lent", t.receivables)}
        {!t.payables.isZero() && part("Borrowed", t.payables)}
      </dl>
    </details>
  );
}

export default async function AccountsPage() {
  const user = await requireUser();
  await amountsHidden();
  const view = await accountsView(await getDb(), user.id);
  if (!view) return (<><PageHeader title="Accounts" /><NoData /></>);
  const own = view.base.settings.baseCurrency;
  const totals = [...view.totals].sort((a, b) => Number(b.currency === own) - Number(a.currency === own));
  return (
    <>
      <PageHeader title="Accounts" sub={subline(`${view.count} ${view.count === 1 ? "account" : "accounts"}`, asOfText(view.base))}>
        <AddAccount currency={own} tone="round" />
      </PageHeader>
      {view.count === 0 ? <Empty>No accounts yet. Add one to keep its balance here.<span className="mt-4 block"><AddAccount currency={own} /></span></Empty> : (
        <div className="grid grid-cols-1 items-start gap-x-6 xl:grid-cols-12">
          {totals.length > 0 && <div className="rows mb-3 xl:sticky xl:top-16 xl:col-span-5">{totals.map((t, i) => <Total key={t.currency} t={t} open={i === 0} />)}</div>}
          <div className={totals.length > 0 ? "min-w-0 xl:col-span-7" : "min-w-0 xl:col-span-12"}>
            {view.sections.map((s) => <Section key={s.title} title={s.title} accounts={s.accounts} />)}
            <Section title="Not counted" note="Left out of net worth on the phone." accounts={view.notCounted} />
            <Section title="Not tracked" note="Ignored on the phone: their transactions aren't counted." accounts={view.ignored} />
            <Section title="Archived" note="Closed accounts, out of net worth." accounts={view.archived} />
          </div>
        </div>
      )}
    </>
  );
}
