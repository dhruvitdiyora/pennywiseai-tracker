import Link from "next/link";
import { Avatar } from "@/components/Avatar";
import { Money } from "@/components/money";
import { Empty, NoData } from "@/components/states";
import { RestoreButton } from "@/components/TransactionEdit";
import { CategoryChip, NeutralChip } from "@/components/TxList";
import { PageHeader, buttonClass } from "@/components/ui";
import { formatShortDay, signOf } from "@/components/format";
import { getDb } from "@/server/db";
import { loadBase, snapshot } from "@/server/queries/common";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";
import { trashList } from "@/server/sync/web";

export const metadata = { title: "Trash · Kharcha Paani" };

const str = (v: unknown) => (typeof v === "string" ? v : "");
const deletedOn = (ms: number) => new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" }).format(new Date(ms));
const BACK = { href: "/transactions", label: "Transactions" };

export default async function TrashPage() {
  const user = await requireUser();
  await amountsHidden();
  const db = await getDb();
  const base = await loadBase(db, user.id);
  if (!base) return (<><PageHeader title="Trash" back={BACK} /><NoData /></>);
  const [items, snap] = await Promise.all([trashList(db, user.id), snapshot(db, base)]);
  return (
    <>
      <PageHeader title="Trash" back={BACK} />
      <div className="max-w-3xl">
        <p className="mb-4 px-3 text-sm text-muted">{items.length === 0 ? "Transactions you delete come here first." : "These aren’t counted anywhere. Restoring one puts it back here, and on your phone at its next sync."}</p>
        {items.length === 0 ? (
          <Empty>Nothing in the trash.<br /><Link href="/transactions" className={`${buttonClass("plain")} mt-4`}>Back to transactions</Link></Empty>
        ) : (
          <ul aria-label="Trash" className="rows">
            {items.map(({ id, data, deletedAt }) => {
              const merchant = snap.aliasByMerchant.get(str(data.merchantName)) ?? str(data.merchantName);
              const type = str(data.transactionType);
              const amount = str(data.amount);
              const category = str(data.category);
              return (
                <li key={`${id}`} className="flex min-h-18 items-center gap-3 p-3">
                  <Avatar avatar={snap.styles.transaction(merchant, category || null)} />
                  <span className="min-w-0 flex-1">
                    <span className="flex items-baseline justify-between gap-2">
                      <span className="min-w-0 truncate font-medium">{merchant}</span>
                      {/^-?\d+(\.\d+)?$/.test(amount) && (
                        <Money amount={amount} currency={str(data.currency) || "INR"} tone={type} sign={signOf(type)} fit={12} className="shrink-0 font-semibold" />
                      )}
                    </span>
                    <span className="mt-0.5 flex min-w-0 items-center gap-1">
                      <NeutralChip icon="calendar">{formatShortDay(str(data.dateTime))}</NeutralChip>
                      {category && <><span aria-hidden="true" className="size-1 shrink-0 rounded-full bg-muted" /><CategoryChip name={category} tone={snap.styles.tone(category)} /></>}
                    </span>
                    {deletedAt > 0 && <span className="mt-0.5 block text-xs text-muted">Deleted {deletedOn(deletedAt)}</span>}
                  </span>
                  <RestoreButton id={id} label={merchant} />
                </li>
              );
            })}
          </ul>
        )}
      </div>
    </>
  );
}
