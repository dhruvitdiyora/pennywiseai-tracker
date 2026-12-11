/**
 * The rows src/core reads: the stored rows of src/server/db/schema.ts, only the columns
 * the money rules use. A query result for those tables fits these as it is (amounts are
 * decimal strings, date-times local strings), so nothing is converted on the way in.
 */

export type TransactionType = "INCOME" | "EXPENSE" | "CREDIT" | "TRANSFER" | "INVESTMENT";

export const INCOME = "INCOME", EXPENSE = "EXPENSE", CREDIT = "CREDIT", TRANSFER = "TRANSFER", INVESTMENT = "INVESTMENT";
export const DEDUCT_SPENT = "DEDUCT_SPENT", ADD_TO_LIMIT = "ADD_TO_LIMIT";

/** A row of `transactions`. */
export interface TransactionRow {
  sourceId: number;
  amount: string;
  currency: string;
  merchantName: string;
  category: string;
  transactionType: string;
  dateTime: string;
  bankName: string | null;
  accountNumber: string | null;
  isRecurring: boolean;
  isDeleted: boolean;
  excludedFromAnalytics: boolean;
  updatedAt?: string | null;
  fromAccount: string | null;
  toAccount: string | null;
  fromBankName: string | null;
  toBankName: string | null;
  loanId: number | null;
  loanContribution: string | null;
  lentSharesTotal: string | null;
  /** Money back (#1525), on a purchase: what came back for it. Missing or null when none. */
  refundedTotal?: string | null;
  /** Money back, on an incoming row: the part that paid purchases back, so isn't income. */
  refundLinkedTotal?: string | null;
  budgetCategory: string | null;
  budgetImpactType: string | null;
  profileId: number | null;
  transferPairId: string | null;
}

/** A row of `transaction_splits`. */
export interface SplitRow {
  sourceId: number;
  transactionId: number;
  category: string;
  amount: string;
}

/** A transaction with its category splits (TransactionWithSplits). */
export interface WithSplits<T extends TransactionRow = TransactionRow> {
  transaction: T;
  splits: SplitRow[];
}

/** A row of `account_balances`: one balance snapshot of an account. */
export interface BalanceRow {
  sourceId: number;
  bankName: string;
  accountLast4: string;
  balance: string;
  timestamp: string;
  isCreditCard: boolean;
  sourceType: string | null;
  accountType: string | null;
  currency: string;
  profileId: number;
  includeInNetWorth: boolean;
  isHidden: boolean;
  isArchived: boolean;
  creditLimit?: string | null;
}

/** A row of `cards`. */
export interface CardRow {
  cardLast4: string;
  bankName: string;
  accountLast4: string | null;
}

/** A row of `loans`. */
export interface LoanRow {
  sourceId: number;
  direction: string;
  originalAmount: string;
  remainingAmount: string;
  currency: string;
  status: string;
  settledAt: string | null;
}

/** A row of `loan_shares` (a split bill's share lent to someone). */
export interface LoanShareRow {
  loanId: number;
  transactionId: number;
}

/** A row of `exchange_rates`. */
export interface RateRow {
  sourceId: number;
  fromCurrency: string;
  toCurrency: string;
  rate: string;
  updatedAt: string;
}

/** A row of `categories`. */
export interface CategoryRow {
  sourceId: number;
  name: string;
  parentId: number | null;
  color?: string;
}
