import Link from "next/link";
import { Money } from "./money";
import { formatDay, signOf, typeName } from "./format";

export interface TxItem {
  id: number;
  dateTime: string;
  merchant: string;
  category: string;
  type: string;
  amount: string;
  currency: string;
  account?: string | null;
  partlyCounted: boolean;
}

/** Transactions as a list of links to their detail pages. */
export function TxList({ rows, label }: { rows: TxItem[]; label: string }) {
  return (
    <ul aria-label={label} className="divide-y divide-line">
      {rows.map((t) => (
        <li key={t.id}>
          <Link href={`/transactions/${t.id}`} className="flex min-h-14 items-center gap-3 rounded-2xl py-2 hover:bg-high">
            <span className="min-w-0 flex-1">
              <span className="block truncate font-medium">{t.merchant}</span>
              <span className="block truncate text-sm text-muted">
                {formatDay(t.dateTime)} · {t.category}{t.account ? ` · ${t.account}` : ""}
                {t.type !== "EXPENSE" && t.type !== "INCOME" ? ` · ${typeName(t.type)}` : ""}
                {t.partlyCounted ? " · not all counted" : ""}
              </span>
            </span>
            <Money amount={t.amount} currency={t.currency} tone={t.type} sign={signOf(t.type)} className="shrink-0 text-right font-medium" />
          </Link>
        </li>
      ))}
    </ul>
  );
}

/** Previous and next page links. */
export function Pager({ page, pages, href }: { page: number; pages: number; href: (page: number) => string }) {
  if (pages <= 1) return null;
  const link = "inline-flex min-h-11 items-center rounded-full bg-high px-5 font-medium";
  return (
    <nav aria-label="Pages" className="mt-4 flex items-center justify-between gap-2 text-sm">
      {page > 1 ? <Link className={link} href={href(page - 1)} rel="prev">Previous</Link> : <span />}
      <span className="text-muted">Page {page} of {pages}</span>
      {page < pages ? <Link className={link} href={href(page + 1)} rel="next">Next</Link> : <span />}
    </nav>
  );
}
