import Link from "next/link";
import { asOfText } from "@/components/AsOf";
import { ImportForm } from "@/components/ImportForm";
import { Card, CardHead, PageHeader } from "@/components/ui";
import { getDb } from "@/server/db";
import { getImportInfo } from "@/server/import/store";
import { loadBase } from "@/server/queries/common";
import { requireUser } from "@/server/session";
import { hasPairedDevice } from "@/server/sync/devices";

export const metadata = { title: "Import · Kharcha Paani" };

const LABELS: Record<string, string> = {
  transactions: "Transactions", transaction_splits: "Category splits", transaction_groups: "Groups",
  categories: "Categories", tags: "Tags", transaction_tag_cross_refs: "Tagged transactions",
  account_balances: "Account balances", cards: "Cards", profiles: "Profiles",
  merchant_aliases: "Merchant names", exchange_rates: "Exchange rates", loans: "Loans", loan_shares: "Shares lent",
};

/** Where the data came from, in plain words: the stored format keeps the name the files have always had. */
const source = (format: string) => (format === "PennyWise Sync" ? "Kept in sync" : format.replace(/^PennyWise Backup v/, "Backup format "));

export default async function ImportPage() {
  const user = await requireUser();
  const db = await getDb();
  const [info, base, syncOn] = await Promise.all([getImportInfo(db, user.id), loadBase(db, user.id), hasPairedDevice(db, user.id)]);
  const skipped = info ? Object.values(info.counts).reduce((n, c) => n + c.skipped, 0) : 0;
  return (
    <>
      <PageHeader title="Import" back={{ href: "/settings", label: "Settings" }} sub={base ? asOfText(base) : "Nothing imported yet"} />
      <div className="grid grid-cols-1 items-start gap-4 xl:grid-cols-12">
      <div className="space-y-4 xl:col-span-5">
        {syncOn ? (
          <Card>
            <CardHead title="Sync is on" />
            <p className="text-sm text-muted">A phone is paired, so its data arrives here by itself. A backup file would fight it: to import one, unpair your phone first in <Link href="/settings/phones" className="font-semibold text-text underline underline-offset-4">Settings</Link>.</p>
          </Card>
        ) : <ImportForm hasData={info !== null} />}
      </div>
      {info && (
        <Card className="xl:col-span-7">
          <CardHead title="On this site" />
          <p className="-mt-1 mb-3 text-sm text-muted">
            {source(info.format)}{info.appVersion && `, app version ${info.appVersion}`}
            {skipped > 0 && `. ${skipped} ${skipped === 1 ? "row" : "rows"} couldn’t be read and ${skipped === 1 ? "was" : "were"} left out`}
          </p>
          <table className="w-full text-sm">
            <thead className="text-left text-muted"><tr><th className="py-1 font-normal">Data</th><th className="text-right font-normal">Stored</th><th className="text-right font-normal">Left out</th></tr></thead>
            <tbody className="tabular-nums">
              {Object.entries(LABELS).map(([key, label]) => (
                <tr key={key} className="border-t border-line/60">
                  <td className="py-2">{label}</td>
                  <td className="text-right">{info.counts[key]?.stored ?? 0}</td>
                  <td className="text-right">{info.counts[key]?.skipped ?? 0}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}
      </div>
    </>
  );
}
