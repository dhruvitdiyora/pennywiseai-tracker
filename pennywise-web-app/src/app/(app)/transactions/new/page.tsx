import { AddTransactionForm } from "@/components/AddTransactionForm";
import { NoData } from "@/components/states";
import { BackLink, PageHeader } from "@/components/ui";
import { getDb } from "@/server/db";
import { accountLabel, everyAccount, loadBase, snapshot } from "@/server/queries/common";
import { requireUser } from "@/server/session";
import { hasPairedDevice } from "@/server/sync/devices";
import { addOptions } from "@/server/sync/web";

export const metadata = { title: "Add transaction · Kharcha Paani" };

export default async function AddTransactionPage() {
  const user = await requireUser();
  const db = await getDb();
  const base = await loadBase(db, user.id);
  if (!base) return (<><PageHeader title="Add transaction" /><NoData /></>);
  const [options, snap, syncOn] = await Promise.all([addOptions(db, user.id), snapshot(db, base), hasPairedDevice(db, user.id)]);
  const labels = new Map(everyAccount(snap.balances).map((a) => [a.key, a.label]));
  const accounts = options.accounts.map((a) => ({
    ...a, label: `${labels.get(a.key) ?? accountLabel({ bankName: a.bankName, accountLast4: a.last4 })} · ${a.currency}`,
  }));
  return (
    <>
      <BackLink href="/transactions">Transactions</BackLink>
      <PageHeader title="Add transaction" sub={syncOn ? "Saved on this site and sent to your phone at its next sync" : undefined} />
      <AddTransactionForm options={{ ...options, accounts }} syncOn={syncOn} />
    </>
  );
}
