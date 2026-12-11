/**
 * How much of each transaction counts, and the per-currency totals built on that.
 *
 * Ports, from the app (`app/src/main/java/com/pennywiseai/tracker/`):
 * - `data/ledger/TransactionFilters.kt`: `countedAmount`, `forTotals` (row and
 *   TransactionWithSplits: splits shrink in proportion).
 * - `data/ledger/PeriodTotals.kt`: `breakdownByCurrency`, `convertedEstimate`, `convertedSpent`.
 * - `data/ledger/TransferPairs.kt`: `isPairedTransferLeg`, `ledgerType`, `countingTransferPairsOnce`.
 *   Not ported: `findUnlinkedTransferPairs`, which repairs rows on the phone before
 *   `transferPairId` existed; a backup already carries the pair ids it found.
 * - `presentation/home/HomeFigures.kt`: `combinedBreakdown`, `combinedTotal`, `moneyInMotion`,
 *   `samePointCutoff` (pure helpers of HomeViewModel).
 */
import { type LocalDate, daysBetween, minDate, plusDays } from "./dates";
import { type Dec, ZERO, atLeastZero, dec, divideToScale } from "./decimal";
import { digits } from "./minor-units";
import { type Convert, convertedEstimate } from "./rates";
import { CREDIT, DEDUCT_SPENT, EXPENSE, INCOME, INVESTMENT, TRANSFER, type TransactionRow, type WithSplits } from "./rows";

// ── TransactionFilters.kt ────────────────────────────────────────────────────

/**
 * countedAmount: nothing when excluded from analytics; else the amount less the loan part
 * (the loan contribution, or all of it when linked without one), less the split shares
 * lent to others, and less money back (#1525: a purchase's refunded part, in its own month,
 * and an incoming row's linked part), never below zero.
 */
export function countedAmount(tx: TransactionRow): Dec {
  if (tx.excludedFromAnalytics) return ZERO;
  const amount = dec(tx.amount);
  const loanPart = tx.loanId == null ? ZERO : tx.loanContribution != null ? dec(tx.loanContribution) : amount;
  const sharesPart = tx.lentSharesTotal != null ? dec(tx.lentSharesTotal) : ZERO;
  const moneyBack = (tx.refundedTotal != null ? dec(tx.refundedTotal) : ZERO).plus(tx.refundLinkedTotal != null ? dec(tx.refundLinkedTotal) : ZERO);
  return atLeastZero(amount.minus(loanPart).minus(sharesPart).minus(moneyBack));
}

/**
 * forTotals: the row as a total sees it, or null when none of it counts. A cut row loses
 * its loan link, shares and money back, so passing it through again changes nothing. Never display it.
 * Returns [tx] itself when nothing was cut.
 */
export function forTotals<T extends TransactionRow>(tx: T): T | null {
  // The common case, without arithmetic: nothing cut from a positive amount.
  if (!tx.excludedFromAnalytics && tx.loanId == null && tx.lentSharesTotal == null && tx.refundedTotal == null && tx.refundLinkedTotal == null && !tx.amount.startsWith("-") && !ZERO_TEXT.test(tx.amount)) return tx;
  const counted = countedAmount(tx);
  if (counted.isZero()) return null;
  if (counted.eq(dec(tx.amount))) return tx;
  return { ...tx, amount: counted.toFixed(), loanId: null, loanContribution: null, lentSharesTotal: null, refundedTotal: null, refundLinkedTotal: null };
}

const ZERO_TEXT = /^0+(\.0+)?$/;

/** Iterable.forTotals. */
export const allForTotals = <T extends TransactionRow>(rows: Iterable<T>): T[] => {
  const out: T[] = [];
  for (const row of rows) {
    const cut = forTotals(row);
    if (cut) out.push(cut);
  }
  return out;
};

/**
 * TransactionWithSplits.forTotals: the splits shrink in proportion. Each split's share comes
 * from rounded running totals (HALF_EVEN, to the currency's digits), the last one taking what
 * is left, so they sum exactly to the counted amount.
 */
export function withSplitsForTotals<T extends TransactionRow>(tw: WithSplits<T>): WithSplits<T> | null {
  const counted = forTotals(tw.transaction);
  if (counted == null) return null;
  if (counted === tw.transaction) return tw;
  if (tw.splits.length === 0) return { transaction: counted, splits: tw.splits };
  const total = dec(tw.transaction.amount);
  const countedAmount = dec(counted.amount);
  let running = ZERO;
  let assigned = ZERO;
  const splits = tw.splits.map((split, i) => {
    running = running.plus(dec(split.amount));
    const upTo = i === tw.splits.length - 1
      ? countedAmount
      : divideToScale(running.times(countedAmount), total, digits(tw.transaction.currency), "HALF_EVEN");
    const share = upTo.minus(assigned);
    assigned = upTo;
    return { ...split, amount: share.toFixed() };
  });
  return { transaction: counted, splits };
}

export const allWithSplitsForTotals = <T extends TransactionRow>(rows: Iterable<WithSplits<T>>): WithSplits<T>[] => {
  const out: WithSplits<T>[] = [];
  for (const row of rows) {
    const cut = withSplitsForTotals(row);
    if (cut) out.push(cut);
  }
  return out;
};

// ── TransferPairs.kt ─────────────────────────────────────────────────────────

/** A TRANSFER row marked as one leg of a pair. */
export const isPairedTransferLeg = (tx: TransactionRow): boolean => tx.transactionType === TRANSFER && tx.transferPairId != null;

function ownLegType(tx: TransactionRow): string {
  const isFrom = tx.accountNumber === tx.fromAccount && (tx.fromBankName == null || tx.bankName === tx.fromBankName);
  const isTo = tx.accountNumber === tx.toAccount && (tx.toBankName == null || tx.bankName === tx.toBankName);
  if (isFrom && !isTo) return EXPENSE;
  if (isTo && !isFrom) return INCOME;
  return TRANSFER;
}

/** ledgerType: a paired leg moves its account as the debit or credit it was. */
export const ledgerType = (tx: TransactionRow): string => (isPairedTransferLeg(tx) ? ownLegType(tx) : tx.transactionType);

/**
 * countingTransferPairsOnce: drops the second leg of each pair, keeping the first leg (in
 * [items] order) that isn't the destination, else the first leg. Order is kept.
 */
export function countingTransferPairsOnce<T>(items: readonly T[], row: (item: T) => TransactionRow): T[] {
  const paired = items.filter((it) => isPairedTransferLeg(row(it)));
  if (paired.length === 0) return [...items];
  const groups = new Map<string | null, T[]>();
  for (const it of paired) {
    const key = row(it).transferPairId;
    const legs = groups.get(key);
    if (legs) legs.push(it);
    else groups.set(key, [it]);
  }
  const counted = new Set<T>();
  for (const legs of groups.values()) counted.add(legs.find((it) => ledgerType(row(it)) !== INCOME) ?? legs[0]!);
  return items.filter((it) => !isPairedTransferLeg(row(it)) || counted.has(it));
}

// ── PeriodTotals.kt ──────────────────────────────────────────────────────────

/** TransactionRepository.MonthlyBreakdown: `total` is income − expenses. */
export interface Breakdown { income: Dec; expenses: Dec; total: Dec }

/**
 * breakdownByCurrency: income, spend and net per currency, over the counted part of each row.
 * A refund (INCOME + DEDUCT_SPENT) shrinks spend instead of adding income, spend floors at
 * zero, and card spend (CREDIT) is spend only when [countCreditAsExpense].
 * Currencies come in first-seen order.
 */
export function breakdownByCurrency(transactions: readonly TransactionRow[], countCreditAsExpense = false): Map<string, Breakdown> {
  const byCurrency = new Map<string, TransactionRow[]>();
  for (const tx of allForTotals(transactions)) {
    const list = byCurrency.get(tx.currency);
    if (list) list.push(tx);
    else byCurrency.set(tx.currency, [tx]);
  }
  const out = new Map<string, Breakdown>();
  for (const [currency, txs] of byCurrency) {
    let refund = ZERO, income = ZERO, rawExpenses = ZERO;
    for (const tx of txs) {
      const amount = dec(tx.amount);
      if (tx.transactionType === INCOME && tx.budgetImpactType === DEDUCT_SPENT) refund = refund.plus(amount);
      if (tx.transactionType === INCOME && tx.budgetImpactType !== DEDUCT_SPENT) income = income.plus(amount);
      if (tx.transactionType === EXPENSE || (countCreditAsExpense && tx.transactionType === CREDIT)) rawExpenses = rawExpenses.plus(amount);
    }
    const expenses = atLeastZero(rawExpenses.minus(refund));
    out.set(currency, { income, expenses, total: income.minus(expenses) });
  }
  return out;
}

/**
 * convertedSpent: Home's "Spent" as one figure: [spent] and [forgiven] each converted
 * (so each conversion rounds on its own, as on the phone), then added. What had no rate
 * is listed per currency, both parts added.
 */
export async function convertedSpent(spent: Map<string, Dec>, forgiven: Map<string, Dec>, target: string, convert: Convert) {
  const a = await convertedEstimate(spent, target, convert);
  const b = await convertedEstimate(forgiven, target, convert);
  const leftOut = new Map<string, Dec>();
  for (const key of new Set([...a.leftOut.keys(), ...b.leftOut.keys()])) {
    leftOut.set(key, (a.leftOut.get(key) ?? ZERO).plus(b.leftOut.get(key) ?? ZERO));
  }
  return { currency: target, total: a.total.plus(b.total), leftOut };
}

// ── HomeFigures.kt ───────────────────────────────────────────────────────────

/**
 * combinedBreakdown: each currency's breakdown converted into [target] and added. One with
 * no rate for its net is skipped whole; the target's own is added as is (case matters here,
 * as in the app). A missing rate for income or expenses alone counts as zero.
 */
export async function combinedBreakdown(breakdowns: Map<string, Breakdown>, target: string, convert: Convert): Promise<Breakdown> {
  let total = ZERO, income = ZERO, expenses = ZERO;
  for (const [currency, b] of breakdowns) {
    if (currency === target) {
      total = total.plus(b.total);
      income = income.plus(b.income);
      expenses = expenses.plus(b.expenses);
    } else {
      const rateTotal = await convert(b.total, currency, target);
      if (rateTotal == null) continue;
      total = total.plus(rateTotal);
      income = income.plus((await convert(b.income, currency, target)) ?? ZERO);
      expenses = expenses.plus((await convert(b.expenses, currency, target)) ?? ZERO);
    }
  }
  return { income, expenses, total };
}

/** combinedTotal: convertedEstimate's total. */
export const combinedTotal = async (byCurrency: Map<string, Dec>, target: string, convert: Convert): Promise<Dec> =>
  (await convertedEstimate(byCurrency, target, convert)).total;

/** "Money in motion": card spend, transfers (a pair once) and investments. */
export interface MotionTotals { credit: Dec; transfer: Dec; investment: Dec }

/**
 * moneyInMotion over [rows], a pair counted once. [amountOf] gives a row's amount in the
 * figure's currency, or null to leave it out; it is asked for every row, whatever its type.
 */
export async function moneyInMotion(rows: readonly TransactionRow[], amountOf: (tx: TransactionRow) => Promise<Dec | null> | Dec | null): Promise<MotionTotals> {
  let credit = ZERO, transfer = ZERO, investment = ZERO;
  for (const tx of countingTransferPairsOnce(rows, (it) => it)) {
    const amount = await amountOf(tx);
    if (amount == null) continue;
    if (tx.transactionType === CREDIT) credit = credit.plus(amount);
    else if (tx.transactionType === TRANSFER) transfer = transfer.plus(amount);
    else if (tx.transactionType === INVESTMENT) investment = investment.plus(amount);
  }
  return { credit, transfer, investment };
}

/** samePointCutoff: as many days into [previous] as [today] is into the cycle from [cycleStart], capped at its end. */
export function samePointCutoff(previous: readonly [LocalDate, LocalDate], cycleStart: LocalDate, today: LocalDate): LocalDate {
  const elapsed = Math.max(0, daysBetween(cycleStart, today));
  return minDate(plusDays(previous[0], elapsed), previous[1]);
}
