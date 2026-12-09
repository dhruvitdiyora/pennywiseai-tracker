import { ConflictActions } from "@/components/ConflictActions";
import { Empty } from "@/components/states";
import { BackLink, Card, PageHeader, Pill } from "@/components/ui";
import { formatMoney } from "@/components/money";
import { MASK } from "@/core/format";
import { getDb } from "@/server/db";
import { amountsHidden } from "@/server/privacy";
import { requireUser } from "@/server/session";
import { conflictList } from "@/server/sync/web";

export const metadata = { title: "Conflicts · PennyWise" };

type Row = Record<string, unknown>;

const TABLES: Record<string, string> = {
  transactions: "Transaction", categories: "Category", account_balances: "Account balance", cards: "Card", budgets: "Budget",
  budget_categories: "Budget category", transaction_splits: "Split", merchant_mappings: "Merchant category", merchant_aliases: "Merchant name",
  subscriptions: "Subscription", recurring_transactions: "Recurring entry", rules: "Rule", loans: "Loan", goals: "Goal", tags: "Tag",
  profiles: "Profile", people: "Person", preferences: "Settings",
};
const tableName = (tbl: string) => TABLES[tbl] ?? tbl.replaceAll("_", " ").replace(/^./, (c) => c.toUpperCase());

/** "merchantName" → "Merchant name". */
const fieldName = (k: string) => k.replace(/([a-z0-9])([A-Z])/g, "$1 $2").toLowerCase().replace(/^./, (c) => c.toUpperCase());

const when = (d: Date) => `${new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit", timeZone: "UTC" }).format(d)} UTC`;

/** Who wrote a version: the phone's name, the site, or an imported backup. */
const by = (device: string | null, deviceId: string | null, changedAt: number) =>
  device ?? (deviceId ? "a phone no longer paired" : changedAt === 0 ? "an imported backup" : "this website");

/** The row's name for a heading: a merchant, a name, or the table alone. */
function title(tbl: string, d: Row | null): string {
  const name = d && (typeof d.merchantName === "string" ? d.merchantName : typeof d.name === "string" ? d.name : typeof d.categoryName === "string" ? d.categoryName : null);
  return name ? `${tableName(tbl)} · ${name}` : tableName(tbl);
}

/** Money and the like stay masked while amounts are hidden, as everywhere on the site. */
const MONEYISH = /amount|balance|limit|total|contribution|price|value/i;

function show(hidden: boolean, key: string, value: unknown, row: Row | null): string {
  if (value === null || value === undefined) return "—";
  if (MONEYISH.test(key) && (typeof value === "string" || typeof value === "number")) {
    if (hidden) return MASK;
    const currency = typeof row?.currency === "string" ? row.currency : null;
    return currency && /^-?\d+(\.\d+)?$/.test(String(value)) ? formatMoney(false, String(value), currency) : String(value);
  }
  if (typeof value === "boolean") return value ? "Yes" : "No";
  if (typeof value === "object") return JSON.stringify(value);
  return String(value);
}

/** The fields that differ between the losing and the kept version (bookkeeping fields left out). */
function changed(lost: Row | null, kept: Row | null): string[] {
  const keys = new Set([...Object.keys(lost ?? {}), ...Object.keys(kept ?? {})]);
  return [...keys].filter((k) => k !== "updatedAt" && k !== "createdAt" && JSON.stringify(lost?.[k] ?? null) !== JSON.stringify(kept?.[k] ?? null));
}

export default async function ConflictsPage() {
  const user = await requireUser();
  const hidden = await amountsHidden();
  const items = await conflictList(await getDb(), user.id);
  return (
    <>
      <BackLink href="/settings">Settings</BackLink>
      <PageHeader title="Conflicts" sub="Versions that lost to a newer change in the last 30 days" />
      {items.length === 0 ? <Empty>No conflicts. When two devices change the same thing, the version that loses shows here for 30 days.</Empty> : (
        <div className="grid grid-cols-1 items-start gap-4 xl:grid-cols-2">
          {items.map((c) => {
            const kept = c.current && !c.current.deleted ? c.current.data : null;
            const lost = c.deleted ? null : c.data;
            const fields = changed(lost, kept);
            const keptBy = c.current ? by(c.current.device, c.current.deviceId, c.current.changedAt) : null;
            return (
              <Card key={c.id}>
                <h2 className="text-lg font-semibold break-words">{title(c.tbl, c.data ?? kept)}</h2>
                <p className="mt-1 text-sm text-muted">
                  From <span className="text-text">{by(c.device, c.deviceId, c.changedAt)}</span>, made {when(new Date(c.changedAt))}; lost {when(c.lostAt)}
                  {keptBy && <> to the version from <span className="text-text">{keptBy}</span></>}.
                </p>
                {c.deleted || !kept ? (
                  <p className="mt-3"><Pill>{c.deleted ? "This version deleted it" : "The kept version deleted it"}</Pill></p>
                ) : null}
                {fields.length > 0 && !c.deleted && kept && (
                  <div className="mt-3 overflow-x-auto">
                    <table className="w-full min-w-0 text-sm">
                      <caption className="sr-only">What differs</caption>
                      <thead>
                        <tr className="text-left text-xs text-muted">
                          <th scope="col" className="py-1.5 pr-3 font-medium">Field</th>
                          <th scope="col" className="py-1.5 pr-3 font-medium">This version</th>
                          <th scope="col" className="py-1.5 font-medium">Kept now</th>
                        </tr>
                      </thead>
                      <tbody>
                        {fields.slice(0, 12).map((k) => (
                          <tr key={k} className="border-t border-line/60 align-top">
                            <th scope="row" className="py-2 pr-3 text-left font-normal text-muted">{fieldName(k)}</th>
                            <td className="py-2 pr-3 font-medium break-all">{show(hidden, k, lost?.[k], lost)}</td>
                            <td className="py-2 break-all">{show(hidden, k, kept[k], kept)}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                    {fields.length > 12 && <p className="mt-1 text-xs text-muted">And {fields.length - 12} more fields.</p>}
                  </div>
                )}
                {fields.length === 0 && !c.deleted && kept && <p className="mt-3 text-sm text-muted">It holds the same as the kept version, apart from when it was saved.</p>}
                <ConflictActions id={c.id} />
              </Card>
            );
          })}
        </div>
      )}
    </>
  );
}
