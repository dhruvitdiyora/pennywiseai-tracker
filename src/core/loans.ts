/**
 * Loans to and from people: what's left on one, and forgiven loans in "Spent".
 *
 * Ports (`app/src/main/java/com/pennywiseai/tracker/`):
 * - `domain/loan/LoanMath.kt`: `isPrincipal`, `principal`, `repaid`, `remaining`.
 * - `data/repository/LoanRepository.kt`: `getSettlementLoss`, `settlementLossByCurrency`,
 *   `getOriginalTransactionForLoan`, and the reads they make through `LoanDao`
 *   (`getLinkedTransactions`, `getOriginalTransactionForLoan`, `getFirstSharedTransactionForLoan`,
 *   `getLentLoansSettledInPeriod`), as functions of the rows.
 *
 * A loan whose first row is a split bill's share is found through the backup's
 * `loan_shares`, which the server doesn't store yet: pass them as [LoanShareRow]s, or
 * such a loan has no source row and is skipped, as the app skips one with no live row.
 */
import { type LocalDate, endOfDay, localDateTime, startOfDay } from "./dates";
import { type Dec, ZERO, atLeastZero, dec } from "./decimal";
import { INCOME, type LoanRow, type LoanShareRow, type TransactionRow } from "./rows";

/** LoanMath.isPrincipal: money out builds a LENT loan, money in a BORROWED one; the rest repays it. */
export const isPrincipal = (direction: string, type: string): boolean => (type === INCOME) === (direction === "BORROWED");

const loanPart = (linked: readonly TransactionRow[], keep: (t: TransactionRow) => boolean): Dec =>
  linked.filter((t) => !t.isDeleted && keep(t)).reduce((s, t) => s.plus(dec(t.loanContribution ?? t.amount)), ZERO);

/** LoanMath.principal. */
export const principal = (direction: string, linked: readonly TransactionRow[]) => loanPart(linked, (t) => isPrincipal(direction, t.transactionType));
/** LoanMath.repaid. */
export const repaid = (direction: string, linked: readonly TransactionRow[]) => loanPart(linked, (t) => !isPrincipal(direction, t.transactionType));
/** LoanMath.remaining: never below zero. */
export const remaining = (originalAmount: Dec, repaidAmount: Dec) => atLeastZero(originalAmount.minus(repaidAmount));

/** LoanDao.getLinkedTransactions: the loan's live rows. */
export const linkedTransactions = <T extends TransactionRow>(loanId: number, transactions: readonly T[]): T[] =>
  transactions.filter((t) => t.loanId === loanId && !t.isDeleted);

/** LoanRepository.getSettlementLoss: what a LENT loan still lacks of its principal; zero for BORROWED. */
export function settlementLoss(loan: LoanRow, transactions: readonly TransactionRow[]): Dec {
  if (loan.direction !== "LENT") return ZERO;
  return remaining(dec(loan.originalAmount), repaid(loan.direction, linkedTransactions(loan.sourceId, transactions)));
}

const byDate = <T extends TransactionRow>(rows: T[]) =>
  rows.map((t, i) => [t, localDateTime(t.dateTime), i] as const).sort((a, b) => (a[1] < b[1] ? -1 : a[1] > b[1] ? 1 : a[2] - b[2])).map(([t]) => t);

/**
 * LoanRepository.getOriginalTransactionForLoan: its earliest live linked row, else the
 * earliest live row it holds a split share of.
 */
export function originalTransactionForLoan<T extends TransactionRow>(loanId: number, transactions: readonly T[], shares: readonly LoanShareRow[] = []): T | null {
  const linked = byDate(linkedTransactions(loanId, transactions));
  if (linked[0]) return linked[0];
  const shared = new Set(shares.filter((s) => s.loanId === loanId).map((s) => s.transactionId));
  return byDate(transactions.filter((t) => shared.has(t.sourceId) && !t.isDeleted))[0] ?? null;
}

/** LoanDao.getLentLoansSettledInPeriod: LENT loans settled in [start, end] (whole days). */
export const lentLoansSettledInPeriod = (loans: readonly LoanRow[], start: LocalDate, end: LocalDate): LoanRow[] =>
  loans.filter((l) => {
    if (l.direction !== "LENT" || l.status !== "SETTLED" || l.settledAt == null) return false;
    const at = localDateTime(l.settledAt);
    return at >= startOfDay(start) && at <= endOfDay(end);
  });

/**
 * LoanRepository.settlementLossByCurrency: each forgiven balance of [loans], per currency,
 * when its source row passes [keep] (the profile and account filter). A loan with no live
 * source row is skipped.
 */
export function settlementLossByCurrency(
  loans: readonly LoanRow[],
  transactions: readonly TransactionRow[],
  keep: (tx: TransactionRow) => boolean,
  shares: readonly LoanShareRow[] = [],
): Map<string, Dec> {
  const out = new Map<string, Dec>();
  for (const loan of loans) {
    const source = originalTransactionForLoan(loan.sourceId, transactions, shares);
    if (source == null || !keep(source)) continue;
    const loss = settlementLoss(loan, transactions);
    if (loss.greaterThan(0)) out.set(loan.currency, (out.get(loan.currency) ?? ZERO).plus(loss));
  }
  return out;
}
