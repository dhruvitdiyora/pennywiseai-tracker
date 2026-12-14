import Link from "next/link";
import { Avatar } from "@/components/Avatar";
import { Money } from "@/components/money";
import { Empty, NoData } from "@/components/states";
import { RestoreButton } from "@/components/TransactionEdit";
import { BackLink, Card, PageHeader } from "@/components/ui";
import { formatDay, signOf, typeName } from "@/components/format";
import { getDb } from "@/server/db";
import { loadBase, snapshot } from "@/server/queries/common";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";
import { trashList } from "@/server/sync/web";

export const metadata = { title: "Trash · Kharcha Paani" };

const str = (v: unknown) => (typeof v === "string" ? v : "");
const deletedOn = (ms: number) => new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" }).format(new Date(ms));

export default async function TrashPage() {
  const user = await requireUser();
  await amountsHidden();
  const db = await getDb();
  const base = await loadBase(db, user.id);
  if (!base) return (<><PageHeader title="Trash" /><NoData /></>);
  const [items, snap] = await Promise.all([trashList(db, user.id), snapshot(db, base)]);
  return (
    <>
      <BackLink href="/transactions">Transactions</BackLink>
      <PageHeader title="Trash" sub="Transactions moved to the trash here or on your phone" />
      {items.length === 0 ? (
        <Empty>Nothing in the trash. <Link href="/transactions" className="text-primary underline">Back to transactions</Link>.</Empty>
      ) : (
        <Card>
          <p className="-mt-1 mb-3 text-sm text-muted">They aren&rsquo;t counted anywhere. Restoring one puts it back here and on your phone at its next sync.</p>
          <ul aria-label="Trash">
            {items.map(({ id, data, deletedAt }) => {
              const merchant = snap.aliasByMerchant.get(str(data.merchantName)) ?? str(data.merchantName);
              const type = str(data.transactionType);
              const amount = str(data.amount);
              const kind = type !== "EXPENSE" && type !== "INCOME" ? ` · ${typeName(type)}` : "";
              return (
                <li key={`${id}`} className="flex min-h-16 flex-wrap items-center gap-x-3 gap-y-1 border-t border-line/60 py-2 first:border-t-0">
                  <Avatar avatar={snap.styles.transaction(merchant, str(data.category) || null)} />
                  <span className="min-w-0 flex-1">
                    <span className="block truncate font-medium">{merchant}</span>
                    <span className="block truncate text-sm text-muted">
                      {formatDay(str(data.dateTime))} · {str(data.category)}{kind}{deletedAt > 0 ? ` · deleted ${deletedOn(deletedAt)}` : ""}
                    </span>
                  </span>
                  {/^-?\d+(\.\d+)?$/.test(amount) && (
                    <Money amount={amount} currency={str(data.currency) || "INR"} tone={type} sign={signOf(type)} className="shrink-0 text-right font-semibold" />
                  )}
                  <RestoreButton id={id} label={merchant} />
                </li>
              );
            })}
          </ul>
        </Card>
      )}
    </>
  );
}
