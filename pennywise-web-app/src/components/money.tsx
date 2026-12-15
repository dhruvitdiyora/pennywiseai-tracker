import { type Dec, dec } from "@/core/decimal";
import { MASK, formatByCurrency, formatCurrency } from "@/core/format";
import { hiddenForRequest } from "@/server/privacy";

type Amount = Dec | string;
const asDec = (a: Amount) => (typeof a === "string" ? dec(a) : a);

/** Money as text: always with its currency, "••••" while amounts are hidden. */
export const formatMoney = (hidden: boolean, amount: Amount, currency: string) => (hidden ? MASK : formatCurrency(asDec(amount), currency));

/** Several currencies' totals as one line, never added together ("₹500 · $10"). */
export const formatTotals = (hidden: boolean, totals: Map<string, Dec>, sign = "") => (hidden ? MASK : formatByCurrency(totals, sign));

/** The colour of each kind of money (globals.css). */
export const TONE: Record<string, string> = {
  INCOME: "text-income", EXPENSE: "text-expense", CREDIT: "text-credit", TRANSFER: "text-transfer",
  INVESTMENT: "text-investment", NEUTRAL: "text-neutral", LOAN: "text-loan",
};

/**
 * An amount in its currency, in tabular figures, masked while amounts are hidden. The page
 * reads the switch first (`await amountsHidden()`); this only looks it up, so it never waits.
 */
export function Money({ amount, currency, tone, sign = "", className = "", fit = 0 }: {
  amount: Amount; currency: string; tone?: string; sign?: string; className?: string;
  /** The most characters that fit at full size; a longer figure is drawn smaller rather than cut (the app's AmountText). */
  fit?: number;
}) {
  const hidden = hiddenForRequest();
  const money = formatMoney(hidden, amount, currency);
  const text = hidden ? money : sign + money;
  const scale = fit > 0 && text.length > fit ? Math.max(0.55, fit / text.length) : 1;
  return <span className={`whitespace-nowrap tabular-nums ${tone ? TONE[tone] ?? "" : ""} ${className}`} style={scale < 1 ? { fontSize: `${scale.toFixed(2)}em` } : undefined}>{text}</span>;
}
