import { AddTransactionForm } from "@/components/AddTransactionForm";
import { NoData } from "@/components/states";
import { BackLink, PageHeader } from "@/components/ui";
import { getDb } from "@/server/db";
import { accountLabel, everyAccount, loadBase, snapshot } from "@/server/queries/common";
import { requireUser } from "@/server/session";
import { addOptions } from "@/server/sync/web";

export const metadata = { title: "Add transaction · PennyWise" };

export default async function AddTransactionPage() {
  const user = await requireUser();
  const db = await getDb();
  const base = await loadBase(db, user.id);
  if (!base) return (<><PageHeader title="Add transaction" /><NoData /></>);
  const [options, snap] = await Promise.all([addOptions(db, user.id), snapshot(db, base)]);
  const labels = new Map(everyAccount(snap.balances).map((a) => [a.key, a.label]));
  const accounts = options.accounts.map((a) => ({
    ...a, label: `${labels.get(a.key) ?? accountLabel({ bankName: a.bankName, accountLast4: a.last4 })} · ${a.currency}`,
  }));
  return (
    <>
      <BackLink href="/transactions">Transactions</BackLink>
      <PageHeader title="Add transaction" sub="Saved on this site and sent to your phone at its next sync" />
      <AddTransactionForm options={{ ...options, accounts }} />
    </>
  );
}
