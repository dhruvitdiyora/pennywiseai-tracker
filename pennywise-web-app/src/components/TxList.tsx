import Link from "next/link";
import type { Dec } from "@/core/decimal";
import type { Avatar as AvatarData, Tone } from "@/core/icons";
import { Avatar } from "./Avatar";
import { Icon, type IconName } from "./icons";
import { Money, formatMoney } from "./money";
import { dayHeading, formatShortDay, formatTime, signOf, typeName } from "./format";
import { toneVars } from "./tone";
import { hiddenForRequest } from "@/server/privacy";
import { MASK } from "@/core/format";
import { buttonClass } from "./ui";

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
  tone: Tone;
  /** To be paid back (PENDING) or paid back (REIMBURSED), as the phone tags it; shown only. */
  reimbursement?: string | null;
}

/** Each kind of money's icon (TransactionItem.kt, transactionTypeIcon). */
export const TYPE_ICON: Record<string, IconName> = { INCOME: "income", EXPENSE: "expense", CREDIT: "card", TRANSFER: "transfer", INVESTMENT: "invest" };
export const typeIcon = (type: string): IconName => TYPE_ICON[type] ?? "receipt";

const chip = "inline-flex h-5 items-center gap-1 rounded-full px-2 text-xs font-medium whitespace-nowrap";
export const NeutralChip = ({ icon, children, className = "" }: { icon?: IconName; children: React.ReactNode; className?: string }) => (
  <span className={`${chip} shrink-0 bg-chip text-muted ${className}`}>{icon && <Icon name={icon} className="size-3 max-[359px]:hidden" />}{children}</span>
);
/** A category's name in its own colour. */
export const CategoryChip = ({ name, tone, className = "" }: { name: string; tone: Tone; className?: string }) => (
  <span className={`${chip} tone min-w-0 bg-[color-mix(in_srgb,var(--t)_20%,transparent)] text-(--c) ${className}`} style={toneVars(tone)}><span className="truncate">{name}</span></span>
);

/** The phone's words for a reimbursement (TransactionItem.kt): a row to be paid back, or paid back. */
export const REIMBURSEMENT: Record<string, string> = { PENDING: "Reimbursable", REIMBURSED: "Reimbursed" };
/**
 * Its reimbursement as the phone tags it, in the phone's tinted chip. The phone draws it in its
 * theme's tertiary, which follows the wallpaper; the site has no tertiary, so it takes the loan blue,
 * the nearest of its own colours to the phone's fixed tertiary (money owed back to you).
 */
export const ReimbursementChip = ({ status, className = "" }: { status: string | null | undefined; className?: string }) => {
  const text = status ? REIMBURSEMENT[status] : undefined;
  return text ? <span className={`${chip} shrink-0 bg-[color-mix(in_srgb,var(--loan)_20%,transparent)] text-loan ${className}`}>{text}</span> : null;
};

/** A transaction's amount with its kind's icon before it, in that kind's colour. */
export function TxAmount({ type, amount, currency }: { type: string; amount: string; currency: string }) {
  return (
    <span className="flex max-w-[46%] shrink-0 items-center justify-end gap-2 text-right">
      <span className={`max-[359px]:hidden ${TONE_OF[type] ?? ""}`}><Icon name={typeIcon(type)} className="size-[18px]" /></span>
      <Money amount={amount} currency={currency} tone={type} sign={signOf(type)} fit={12} className="font-semibold tracking-[.02em]" />
    </span>
  );
}
const TONE_OF: Record<string, string> = { INCOME: "text-income", EXPENSE: "text-expense", CREDIT: "text-credit", TRANSFER: "text-transfer", INVESTMENT: "text-investment" };

function Row({ t, showDate }: { t: TxItem; showDate: boolean }) {
  const kind = t.type !== "EXPENSE" && t.type !== "INCOME" ? typeName(t.type) : null;
  return (
    <li>
      <Link href={`/transactions/${t.id}`} className="tap flex min-h-18 items-center gap-3 px-3 py-3 -outline-offset-2">
        <Avatar avatar={t.avatar} />
        <span className="min-w-0 flex-1">
          <span className="block truncate font-medium">{t.merchant}</span>
          {/* One line, as in the app: a chip with no room left falls to a second line that is cut off. Screen readers get them all. */}
          <span className="mt-0.5 flex h-5 flex-wrap gap-x-1 gap-y-2 overflow-hidden">
            <span className="flex max-w-full min-w-0 items-center gap-1">
              <NeutralChip icon={showDate ? "calendar" : "clock"}>{showDate ? formatShortDay(t.dateTime) : formatTime(t.dateTime)}</NeutralChip>
              <span aria-hidden="true" className="size-1 shrink-0 rounded-full bg-muted" />
              {t.reimbursement && REIMBURSEMENT[t.reimbursement] ? (
                // The label always stays; the category only with room for about 5 letters, else it falls to a
                // cut-off second line (the icon still shows it, screen readers still read it). Laid out right to
                // left so the label is placed first; the category's basis is those 5 letters, growing to its name.
                <span className="flex h-5 min-w-0 flex-row-reverse flex-wrap justify-end gap-x-1 gap-y-2 overflow-hidden">
                  <ReimbursementChip status={t.reimbursement} />
                  <CategoryChip name={t.category} tone={t.tone} className="max-w-max grow basis-[calc(6ch+1rem)]" />
                </span>
              ) : (
                <CategoryChip name={t.category} tone={t.tone} />
              )}
            </span>
            {kind && <span className="sr-only">{kind}</span>}
            {t.partlyCounted && <NeutralChip>Not all counted</NeutralChip>}
            {t.account && <NeutralChip>{t.account}</NeutralChip>}
          </span>
        </span>
        <TxAmount type={t.type} amount={t.amount} currency={t.currency} />
      </Link>
    </li>
  );
}

/** What a day's heading says on the right: its net per currency ("-₹500 · +$10"), or nothing when it nets to nothing. */
export interface DayTotalProps { net: [string, Dec][]; inOut: { currency: string; moneyIn: Dec; moneyOut: Dec }[] }

function DayHead({ title, total }: { title: string; total?: DayTotalProps }) {
  const hidden = hiddenForRequest();
  const net = !total?.net.length ? null : hidden ? MASK : total.net.map(([c, a]) => `${a.isNegative() ? "−" : "+"}${formatMoney(false, a.abs(), c)}`).join(" · ");
  // Hidden, one masked line: a line per currency would still say how many there are.
  const inOut = !total?.inOut.length ? [] : hidden ? [`In ${MASK} · Out ${MASK}`]
    : total.inOut.map((x) => `In ${formatMoney(false, x.moneyIn, x.currency)} · Out ${formatMoney(false, x.moneyOut, x.currency)}`);
  return (
    <div className="px-4 pt-4 pb-2">
      <div className="flex items-center gap-2">
        <span aria-hidden="true" className="h-4 w-1 shrink-0 rounded-full bg-primary" />
        <h3 className="shrink-0 font-semibold">{title}</h3>
        {net && <p className="ml-auto min-w-0 text-right text-sm text-muted tabular-nums"><span className="sr-only">Total </span>{net}</p>}
      </div>
      {inOut.map((line) => <p key={line} className="text-right text-xs text-muted tabular-nums">{line}</p>)}
    </div>
  );
}

/**
 * Transactions as links to their detail pages, in the app's joined rows. With [today], they are
 * grouped under day headings (Today, Yesterday, …), with each day's total from [days] when given,
 * and show their time; without, each shows its date.
 */
export function TxList({ rows, label, today, days: totals }: { rows: TxItem[]; label: string; today?: string; days?: Map<string, DayTotalProps> }) {
  if (!today) {
    return <ul aria-label={label} className="rows">{rows.map((t) => <Row key={t.id} t={t} showDate />)}</ul>;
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
        <section key={d.day} aria-label={dayHeading(d.day, today)}>
          <DayHead title={dayHeading(d.day, today)} total={totals?.get(d.day)} />
          <ul className="rows">{d.rows.map((t) => <Row key={t.id} t={t} showDate={false} />)}</ul>
        </section>
      ))}
    </div>
  );
}

/** Previous and next page links. */
export function Pager({ page, pages, href }: { page: number; pages: number; href: (page: number) => string }) {
  if (pages <= 1) return null;
  return (
    <nav aria-label="Pages" className="mt-4 flex items-center justify-between gap-2 text-sm">
      {page > 1 ? <Link className={buttonClass("plain")} href={href(page - 1)} rel="prev">Previous</Link> : <span />}
      <span className="text-muted">Page {page} of {pages}</span>
      {page < pages ? <Link className={buttonClass("plain")} href={href(page + 1)} rel="next">Next</Link> : <span />}
    </nav>
  );
}
