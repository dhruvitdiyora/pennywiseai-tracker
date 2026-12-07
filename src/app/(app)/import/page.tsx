import { AsOf } from "@/components/AsOf";
import { ImportForm } from "@/components/ImportForm";
import { Card, Title } from "@/components/ui";
import { getDb } from "@/server/db";
import { getImportInfo } from "@/server/import/store";
import { requireOwner } from "@/server/session";

export const metadata = { title: "Import · PennyWise" };

const LABELS: Record<string, string> = {
  transactions: "Transactions", transaction_splits: "Category splits", transaction_groups: "Groups",
  categories: "Categories", tags: "Tags", transaction_tag_cross_refs: "Tagged transactions",
  account_balances: "Account balances", cards: "Cards", profiles: "Profiles",
  merchant_aliases: "Merchant names", exchange_rates: "Exchange rates", loans: "Loans", loan_shares: "Shares lent",
};

export default async function ImportPage() {
  await requireOwner();
  const info = await getImportInfo(await getDb());
  const skipped = info ? Object.values(info.counts).reduce((n, c) => n + c.skipped, 0) : 0;
  return (
    <>
      <Title>Import</Title>
      {info && <AsOf created={info.backupCreated} />}
      <ImportForm hasData={info !== null} />
      {info && (
        <Card className="mt-4">
          <h2 className="text-lg font-semibold">On this site</h2>
          <p className="mb-3 text-sm text-muted">
            {info.format}{info.appVersion && `, app ${info.appVersion}`}
            {skipped > 0 && `. ${skipped} ${skipped === 1 ? "row" : "rows"} couldn’t be read and ${skipped === 1 ? "was" : "were"} left out`}
          </p>
          <table className="w-full text-sm">
            <thead className="text-left text-muted"><tr><th className="py-1 font-normal">Data</th><th className="text-right font-normal">Stored</th><th className="text-right font-normal">Left out</th></tr></thead>
            <tbody className="tabular-nums">
              {Object.entries(LABELS).map(([key, label]) => (
                <tr key={key} className="border-t border-line">
                  <td className="py-2">{label}</td>
                  <td className="text-right">{info.counts[key]?.stored ?? 0}</td>
                  <td className="text-right">{info.counts[key]?.skipped ?? 0}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}
    </>
  );
}
