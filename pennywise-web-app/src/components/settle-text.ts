import { formatMoney } from "./money";
import { formatDay } from "./format";

/** What the confirm for settling one loan reads from the person's page. */
interface Loan { id: number; direction: "LENT" | "BORROWED"; originalAmount: string; remainingAmount: string; currency: string }
interface Bill { sourceId: number; merchantName: string; dateTime: string; currency: string }
interface OnLoan { bill: Bill; amount: string; loan: { id: number } }

/** A bill as the confirm names it: "Example Cafe (3 Dec)". */
export const billName = (b: Bill) => `${b.merchantName} (${formatDay(b.dateTime)})`;

/**
 * The words of Settle's confirm for one loan, each amount in its own currency and masked while
 * amounts are hidden. [from]: the split share or bill paid for you the button sits on, if any;
 * [onLoans]: every share and bill paid for you with this person, to name the loan's other bills.
 */
export function settleText(hidden: boolean, person: string, loan: Loan, onLoans: OnLoan[], from?: { item: OnLoan; owed: boolean }) {
  const what = !from
    ? `${loan.direction === "LENT" ? "You lent" : "You borrowed"} ${formatMoney(hidden, loan.originalAmount, loan.currency)}`
    : from.owed
      ? `${person}'s share of ${from.item.bill.merchantName}, ${formatMoney(hidden, from.item.amount, from.item.bill.currency)}`
      : `Your part of ${from.item.bill.merchantName}, which ${person} paid, ${formatMoney(hidden, from.item.amount, from.item.bill.currency)}`;
  const others = onLoans.filter((x) => x.loan.id === loan.id && x.bill.sourceId !== from?.item.bill.sourceId).map((x) => billName(x.bill));
  return { what, left: formatMoney(hidden, loan.remainingAmount, loan.currency), others };
}
