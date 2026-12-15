/**
 * The Transactions list: its filters and its per-currency totals.
 *
 * Ports (`app/src/main/java/com/pennywiseai/tracker/`):
 * - `presentation/transactions/TransactionListFilters.kt`: `filterByCategories`,
 *   `CategorySplitShares`, `filterByType`, `filterBySearch` / `matchesSearch`, `filterByTag`,
 *   `filterableCategories`. The SMS body that search also reads on the phone isn't stored here.
 * - `presentation/transactions/TransactionListTotals.kt`: `calculateCurrencyGroupedTotals`
 *   and `resolveFilteredTotals`.
 * - `data/database/dao/TransactionDao.kt`: the rows of an account's own page ([rowsOfAccount]).
 * - `utils/CurrencyUtils.kt`: `sortCurrencies` (INR first, then A–Z).
 * The list shows every live row of the window in full; only the totals cut rows to what
 * counts ([forTotals]). Currencies are never added together except by [resolveFilteredTotals]
 * in unified mode, which converts first.
 */
import { type TypeFilter, transactionTypes } from "./analytics";
import { localDateTime } from "./dates";
import { type Dec, ZERO, atLeastZero, dec, sum } from "./decimal";
import { allForTotals, countingTransferPairsOnce, forTotals, withSplitsForTotals } from "./ledger";
import type { Convert } from "./rates";
import { CREDIT, DEDUCT_SPENT, EXPENSE, INCOME, INVESTMENT, TRANSFER, type SplitRow, type TransactionRow } from "./rows";

const hasCategory = (categories: ReadonlySet<string>, name: string) => {
  const lower = name.toLowerCase();
  for (const c of categories) if (c.toLowerCase() === lower) return true;
  return false;
};

const splitsById = (splits: readonly SplitRow[]) => {
  const out = new Map<number, SplitRow[]>();
  for (const s of splits) {
    const list = out.get(s.transactionId);
    if (list) list.push(s);
    else out.set(s.transactionId, [s]);
  }
  return out;
};

/** filterByCategories: a split row by its splits' categories, any other by its own; case ignored. */
export function filterByCategories<T extends TransactionRow>(rows: readonly T[], categories: ReadonlySet<string>, splits: readonly SplitRow[]): T[] {
  const byTx = splitsById(splits);
  return rows.filter((tx) => {
    const own = byTx.get(tx.sourceId);
    return own ? own.some((s) => hasCategory(categories, s.category)) : hasCategory(categories, tx.category);
  });
}

/** CategorySplitShares: the part of each split row that falls in a category filter (#1192). */
export class CategorySplitShares {
  private readonly byTx: Map<number, SplitRow[]>;
  constructor(private readonly categories: ReadonlySet<string>, splits: readonly SplitRow[]) {
    this.byTx = splitsById(splits);
  }

  /** The amount of [tx]'s splits in the filter, or null when it isn't split. */
  shareOf(tx: TransactionRow): Dec | null {
    const splits = this.byTx.get(tx.sourceId);
    if (!splits) return null;
    return sum(splits.filter((s) => hasCategory(this.categories, s.category)).map((s) => dec(s.amount)));
  }

  /** The amount [tx] shows: its share when split, else its own amount. */
  shownAmount(tx: TransactionRow): Dec {
    return this.shareOf(tx) ?? dec(tx.amount);
  }

  /** [tx] as the totals count it: cut whole, splits cut in proportion, then only the filter's splits. */
  forTotals<T extends TransactionRow>(tx: T): T | null {
    const splits = this.byTx.get(tx.sourceId);
    if (!splits) return forTotals(tx);
    const counted = withSplitsForTotals({ transaction: tx, splits });
    if (counted == null) return null;
    const share = sum(counted.splits.filter((s) => hasCategory(this.categories, s.category)).map((s) => dec(s.amount)));
    return forTotals({ ...tx, amount: share.toFixed(), loanId: null, loanContribution: null, lentSharesTotal: null, refundedTotal: null, refundLinkedTotal: null });
  }
}

/** filterByType. */
export function filterByType<T extends TransactionRow>(rows: readonly T[], filter: TypeFilter): T[] {
  const types = transactionTypes(filter);
  return types == null ? [...rows] : rows.filter((t) => types.has(t.transactionType));
}

/** The text a search reads besides the row's own: its tags and its merchant's alias. */
export interface SearchFields {
  description?: string | null;
  reference?: string | null;
}

const contains = (text: string | null | undefined, query: string) => text != null && text.toLowerCase().includes(query);

/** Partial match on the plain amount, so "1,000" finds 1000.00. Non-numeric queries never match. */
function amountMatchesSearch(query: string, amount: Dec): boolean {
  const cleaned = query.replaceAll(",", "").replaceAll(" ", "").trim();
  return cleaned.length > 0 && /^[\d.]+$/.test(cleaned) && amount.toFixed().includes(cleaned);
}

/**
 * matchesSearch: [query] in the merchant, description, reference, a tag or the merchant's
 * alias (case ignored), or in the amount shown.
 *
 * The amount is compared as BigDecimal.toPlainString prints it, which keeps the stored
 * scale ("1000.00"). [shownAmount] is a Decimal, which drops trailing zeros, so the stored
 * string is used when the row shows its own amount.
 */
export function matchesSearch(
  tx: TransactionRow & SearchFields,
  query: string,
  tags: readonly string[] | undefined,
  merchantAlias: string | undefined,
  shownAmount?: Dec,
): boolean {
  const q = query.toLowerCase();
  return contains(tx.merchantName, q) || contains(tx.description, q) || contains(tx.reference, q) ||
    (tags?.some((t) => contains(t, q)) ?? false) || contains(merchantAlias, q) ||
    (shownAmount == null ? amountMatchesSearchPlain(query, tx.amount) : amountMatchesSearch(query, shownAmount));
}

function amountMatchesSearchPlain(query: string, plain: string): boolean {
  const cleaned = query.replaceAll(",", "").replaceAll(" ", "").trim();
  return cleaned.length > 0 && /^[\d.]+$/.test(cleaned) && plain.includes(cleaned);
}

/** filterBySearch: a blank query is no search. [amountOf] is the amount shown (a split share under a category filter). */
export function filterBySearch<T extends TransactionRow & SearchFields>(
  rows: readonly T[],
  query: string,
  tagsById: ReadonlyMap<number, readonly string[]>,
  aliasByMerchant: ReadonlyMap<string, string>,
  amountOf?: (tx: T) => Dec,
): T[] {
  if (query.trim() === "") return [...rows];
  return rows.filter((tx) => matchesSearch(tx, query, tagsById.get(tx.sourceId), aliasByMerchant.get(tx.merchantName), amountOf?.(tx)));
}

/** filterByTag: rows carrying exactly [tag], case ignored; null = no filter. */
export function filterByTag<T extends TransactionRow>(rows: readonly T[], tag: string | null, tagsById: ReadonlyMap<number, readonly string[]>): T[] {
  if (tag == null) return [...rows];
  const lower = tag.toLowerCase();
  return rows.filter((tx) => tagsById.get(tx.sourceId)?.some((t) => t.toLowerCase() === lower) ?? false);
}

/** filterableCategories: the categories present (splits included) and their parents, A–Z. */
export function filterableCategories(rows: readonly TransactionRow[], allSplits: readonly SplitRow[], parentOf: ReadonlyMap<string, string>): string[] {
  const ids = new Set(rows.map((t) => t.sourceId));
  const present = [...new Set([...rows.map((t) => t.category), ...allSplits.filter((s) => ids.has(s.transactionId)).map((s) => s.category)])];
  const all = [...new Set([...present, ...present.map((c) => parentOf.get(c)).filter((c): c is string => c != null)])];
  return all.sort((a, b) => (a < b ? -1 : a > b ? 1 : 0));
}

/** CurrencyUtils.sortCurrencies: INR first, then alphabetical. */
export function sortCurrencies(currencies: Iterable<string>): string[] {
  return [...new Set(currencies)].sort((a, b) => (a === "INR" ? -1 : b === "INR" ? 1 : a < b ? -1 : a > b ? 1 : 0));
}

// ── Totals ───────────────────────────────────────────────────────────────────

export interface CurrencyTotals {
  currency: string;
  income: Dec;
  expenses: Dec;
  credit: Dec;
  transfer: Dec;
  investment: Dec;
  /** income − expenses (CurrencyTotals.netBalance). */
  net: Dec;
  transactionCount: number;
}

export interface CurrencyGroupedTotals {
  /** In [currencies] order. */
  byCurrency: Map<string, CurrencyTotals>;
  currencies: string[];
  /** Rows counted (some of them counts). */
  transactionCount: number;
}

/**
 * calculateCurrencyGroupedTotals: per currency, over the counted part of each row. A refund
 * shrinks expenses (floored at zero) instead of adding income; a transfer pair counts once.
 * [rows] are already cut by a category filter's [CategorySplitShares.forTotals] when one applies.
 */
export function currencyGroupedTotals(rows: readonly TransactionRow[]): CurrencyGroupedTotals {
  const counted = allForTotals(rows);
  interface Acc { refund: Dec; income: Dec; expenses: Dec; credit: Dec; investment: Dec; transfers: TransactionRow[]; count: number }
  const byCurrency = new Map<string, Acc>();
  for (const tx of counted) {
    let acc = byCurrency.get(tx.currency);
    if (!acc) byCurrency.set(tx.currency, (acc = { refund: ZERO, income: ZERO, expenses: ZERO, credit: ZERO, investment: ZERO, transfers: [], count: 0 }));
    acc.count++;
    switch (tx.transactionType) {
      case INCOME:
        if (tx.budgetImpactType === DEDUCT_SPENT) acc.refund = acc.refund.plus(dec(tx.amount));
        else acc.income = acc.income.plus(dec(tx.amount));
        break;
      case EXPENSE: acc.expenses = acc.expenses.plus(dec(tx.amount)); break;
      case CREDIT: acc.credit = acc.credit.plus(dec(tx.amount)); break;
      case INVESTMENT: acc.investment = acc.investment.plus(dec(tx.amount)); break;
      case TRANSFER: acc.transfers.push(tx); break;
    }
  }
  const currencies = sortCurrencies(byCurrency.keys());
  const totals = new Map<string, CurrencyTotals>();
  for (const currency of currencies) {
    const a = byCurrency.get(currency)!;
    const expenses = atLeastZero(a.expenses.minus(a.refund));
    totals.set(currency, {
      currency, income: a.income, expenses, credit: a.credit,
      transfer: sum(countingTransferPairsOnce(a.transfers, (t) => t).map((t) => dec(t.amount))),
      investment: a.investment, net: a.income.minus(expenses), transactionCount: a.count,
    });
  }
  return { byCurrency: totals, currencies, transactionCount: counted.length };
}

export interface FilteredTotals {
  currency: string;
  income: Dec;
  expenses: Dec;
  credit: Dec;
  transfer: Dec;
  investment: Dec;
  net: Dec;
  transactionCount: number;
  /** Unified mode: the currencies with no rate into [currency], added as nothing. */
  leftOut: string[];
}

const emptyTotals = (currency: string): CurrencyTotals =>
  ({ currency, income: ZERO, expenses: ZERO, credit: ZERO, transfer: ZERO, investment: ZERO, net: ZERO, transactionCount: 0 });

/**
 * resolveFilteredTotals: one currency's bucket, or in unified mode every bucket converted
 * into [currency] (a pair with no rate adds nothing, and is listed in [leftOut]).
 *
 * The app adds nothing for a missing rate without saying so; [leftOut] names each currency
 * whose income, expenses, card spend, transfers or investments couldn't be converted.
 */
export async function resolveFilteredTotals(grouped: CurrencyGroupedTotals, currency: string, unified: boolean, convert: Convert): Promise<FilteredTotals> {
  if (unified && grouped.byCurrency.size > 0) {
    let income = ZERO, expenses = ZERO, credit = ZERO, transfer = ZERO, investment = ZERO, count = 0;
    const leftOut = new Set<string>();
    for (const [cur, t] of grouped.byCurrency) {
      count += t.transactionCount;
      if (cur === currency) {
        income = income.plus(t.income); expenses = expenses.plus(t.expenses); credit = credit.plus(t.credit);
        transfer = transfer.plus(t.transfer); investment = investment.plus(t.investment);
        continue;
      }
      const into = async (amount: Dec) => {
        const v = await convert(amount, cur, currency);
        if (v == null) leftOut.add(cur);
        return v ?? ZERO;
      };
      income = income.plus(await into(t.income)); expenses = expenses.plus(await into(t.expenses));
      credit = credit.plus(await into(t.credit)); transfer = transfer.plus(await into(t.transfer));
      investment = investment.plus(await into(t.investment));
    }
    return { currency, income, expenses, credit, transfer, investment, net: income.minus(expenses), transactionCount: count, leftOut: [...leftOut] };
  }
  const t = grouped.byCurrency.get(currency) ?? emptyTotals(currency);
  return { ...t, currency, leftOut: [] };
}

/** filterTransactionsByAccount: rows whose "bankName_accountNumber" is [accountKey]; blank = all. */
export function filterByAccount<T extends TransactionRow>(rows: readonly T[], accountKey: string | null): T[] {
  if (accountKey == null || accountKey.trim() === "") return [...rows];
  return rows.filter((tx) => `${tx.bankName}_${tx.accountNumber}` === accountKey);
}

/** A side of a transfer, as the app matches it: bank and last digits exactly. */
const names = (bank: string | null, account: string | null, of: AccountId) => bank === of.bankName && account === of.accountLast4;
interface AccountId { bankName: string; accountLast4: string }
const seconds = (at: string) => Math.floor(Date.parse(`${localDateTime(at).slice(0, 23)}Z`) / 1000);

/**
 * TRANSACTIONS_BY_ACCOUNT_SQL (TransactionDao.kt): the rows of an account's own page. Those filed
 * under it, or under its bank with no account; and a transfer filed under another account that
 * names this one on either side, unless it is one of a marked pair or this account already has
 * its own row for it (same amount and currency within the hour, money the right way).
 */
export function rowsOfAccount<T extends TransactionRow>(rows: readonly T[], account: AccountId): T[] {
  const own = rows.filter((o) => o.bankName === account.bankName && o.accountNumber === account.accountLast4);
  return rows.filter((t) => {
    if (t.bankName === account.bankName && (t.accountNumber === account.accountLast4 || t.accountNumber == null)) return true;
    if (t.transactionType !== TRANSFER || t.transferPairId != null) return false;
    const into = names(t.toBankName, t.toAccount, account), outOf = names(t.fromBankName, t.fromAccount, account);
    if (!into && !outOf) return false;
    return !own.some((o) => o.currency === t.currency && Number(o.amount) === Number(t.amount)
      && Math.abs(seconds(o.dateTime) - seconds(t.dateTime)) <= 3600
      && (o.transactionType === TRANSFER || (into && o.transactionType === INCOME) || (outOf && o.transactionType === EXPENSE)));
  });
}
