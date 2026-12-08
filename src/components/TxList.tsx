import Link from "next/link";
import type { Avatar as AvatarData } from "@/core/icons";
import { Avatar } from "./Avatar";
import { Money } from "./money";
import { dayHeading, formatDay, formatTime, signOf, typeName } from "./format";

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
  avatar: AvatarData;
}

function Row({ t, showDate }: { t: TxItem; showDate: boolean }) {
  const kind = t.type !== "EXPENSE" && t.type !== "INCOME" ? typeName(t.type) : null;
  return (
    <li>
      <Link href={`/transactions/${t.id}`} className="-mx-2 flex min-h-16 items-center gap-3 rounded-2xl px-2 py-2 transition-colors hover:bg-[color-mix(in_srgb,var(--text)_6%,transparent)]">
        <Avatar avatar={t.avatar} />
        <span className="min-w-0 flex-1">
          <span className="block truncate font-medium">{t.merchant}</span>
          <span className="block truncate text-sm text-muted">
            {showDate ? formatDay(t.dateTime) : formatTime(t.dateTime)} · {t.category}
            {t.account ? ` · ${t.account}` : ""}{kind ? ` · ${kind}` : ""}{t.partlyCounted ? " · not all counted" : ""}
          </span>
        </span>
        <Money amount={t.amount} currency={t.currency} tone={t.type} sign={signOf(t.type)} className="shrink-0 text-right font-semibold" />
      </Link>
    </li>
  );
}

/**
 * Transactions as links to their detail pages, each with the app's avatar. With [today],
 * rows are grouped under day headings (Today, Yesterday, …) and show their time.
 */
export function TxList({ rows, label, today }: { rows: TxItem[]; label: string; today?: string }) {
  if (!today) {
    return <ul aria-label={label}>{rows.map((t) => <Row key={t.id} t={t} showDate />)}</ul>;
  }
  const days: { day: string; rows: TxItem[] }[] = [];
  for (const t of rows) {
    const day = t.dateTime.slice(0, 10);
    if (days.at(-1)?.day === day) days.at(-1)!.rows.push(t);
    else days.push({ day, rows: [t] });
  }
  return (
    <div aria-label={label} role="group">
      {days.map((d) => (
        <section key={d.day} aria-label={dayHeading(d.day, today)} className="not-first:mt-2">
          <h3 className="pt-1 pb-0.5 text-xs font-semibold tracking-wide text-muted uppercase">{dayHeading(d.day, today)}</h3>
          <ul>{d.rows.map((t) => <Row key={t.id} t={t} showDate={false} />)}</ul>
        </section>
      ))}
    </div>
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
