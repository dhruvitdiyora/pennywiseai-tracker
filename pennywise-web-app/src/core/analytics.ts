/**
 * The Analytics screen's figures.
 *
 * Ports (`app/src/main/java/com/pennywiseai/tracker/`):
 * - `domain/model/TransactionTypeFilter.kt`: the type views and the ones that net refunds.
 * - `domain/spending/AnalyticsRows.kt`: `analyticsRowsFor`, `netOf`, `refundNetting`,
 *   `defaultTypeFilter`.
 * - `data/database/entity/TransactionWithSplits.kt`: `getAmountByCategory`.
 * - `data/database/entity/CategoryEntity.kt`: `parentNameOf`, `expandWithChildren`.
 * - `presentation/analytics/AnalyticsViewModel.kt`, the pure logic inside its `uiState`
 *   ([analyticsSummary]): the headline total, the category rows (sub-categories rolled into
 *   their parent, refunds netted per category, each floored at zero), the top merchants and
 *   the average. The ViewModel's Android parts (strings, colours, charts, the tag, account
 *   and weekday groups) are not ported; its history and forecast are in periods.ts. Its total is private there, so only
 *   the helpers above are checked against the app's golden figures; this composition is
 *   checked by comparing screens with the phone.
 */
import { type LocalDate, plusDays, plusMonths, toLocalDate } from "./dates";
import { type Dec, ZERO, atLeastZero, dec, divideToScale } from "./decimal";
import { allWithSplitsForTotals, countingTransferPairsOnce, forTotals } from "./ledger";
import { CREDIT, DEDUCT_SPENT, EXPENSE, INCOME, INVESTMENT, TRANSFER, type CategoryRow, type TransactionRow, type WithSplits } from "./rows";

export type TypeFilter = "ALL" | "INCOME" | "EXPENSE" | "CREDIT" | "SPENDING" | "TRANSFER" | "INVESTMENT";
export const TYPE_FILTERS: readonly TypeFilter[] = ["ALL", "INCOME", "EXPENSE", "CREDIT", "SPENDING", "TRANSFER", "INVESTMENT"];

/** TransactionTypeFilter.transactionTypes: null = every type. */
export function transactionTypes(filter: TypeFilter): ReadonlySet<string> | null {
  switch (filter) {
    case "ALL": return null;
    case "SPENDING": return new Set([EXPENSE, CREDIT]);
    case "INCOME": return new Set([INCOME]);
    case "EXPENSE": return new Set([EXPENSE]);
    case "CREDIT": return new Set([CREDIT]);
    case "TRANSFER": return new Set([TRANSFER]);
    case "INVESTMENT": return new Set([INVESTMENT]);
  }
}

/** TransactionTypeFilter.netsRefunds: the spend views. */
export const netsRefunds = (filter: TypeFilter) => filter === "EXPENSE" || filter === "SPENDING";

/** defaultTypeFilter: Spending with card spend counted as expense, else Expense. */
export const defaultTypeFilter = (countCreditCardAsExpense: boolean): TypeFilter => (countCreditCardAsExpense ? "SPENDING" : "EXPENSE");

/**
 * analyticsRowsFor: [filter]'s types, cut to what counts ([withSplitsForTotals]), refunds
 * dropped from the Income view, a transfer pair once.
 */
export function analyticsRowsFor<T extends TransactionRow>(rows: readonly WithSplits<T>[], filter: TypeFilter): WithSplits<T>[] {
  const types = transactionTypes(filter);
  const typed = types == null ? rows : rows.filter((r) => types.has(r.transaction.transactionType));
  const counted = allWithSplitsForTotals(typed).filter((r) => !(filter === "INCOME" && r.transaction.budgetImpactType === DEDUCT_SPENT));
  return countingTransferPairsOnce(counted, (r) => r.transaction);
}

/** netOf: [gross] less [refund], floored at zero. */
export const netOf = (gross: Dec, refund: Dec | null | undefined): Dec => atLeastZero(gross.minus(refund ?? ZERO));

/** getAmountByCategory: the splits summed per category, else the whole amount under its category. */
export function amountByCategory(tw: WithSplits): Map<string, Dec> {
  const out = new Map<string, Dec>();
  if (tw.splits.length === 0) {
    out.set(tw.transaction.category, dec(tw.transaction.amount));
    return out;
  }
  for (const s of tw.splits) out.set(s.category, (out.get(s.category) ?? ZERO).plus(dec(s.amount)));
  return out;
}

/** parentNameOf: a sub-category's name → its parent's. */
export function parentNameOf(categories: readonly CategoryRow[]): Map<string, string> {
  const byId = new Map(categories.map((c) => [c.sourceId, c]));
  const out = new Map<string, string>();
  for (const c of categories) {
    const parent = c.parentId == null ? undefined : byId.get(c.parentId);
    if (parent) out.set(c.name, parent.name);
  }
  return out;
}

/** expandWithChildren: [names] plus every child of a named top-level category. */
export function expandWithChildren(categories: readonly CategoryRow[], names: readonly string[]): Set<string> {
  const byName = new Map(categories.map((c) => [c.name, c]));
  const parentIds = new Set(names.map((n) => byName.get(n)).filter((c) => c != null && c.parentId == null).map((c) => c!.sourceId));
  return new Set([...names, ...categories.filter((c) => c.parentId != null && parentIds.has(c.parentId)).map((c) => c.name)]);
}

export interface RefundNetting {
  total: Dec;
  byCategory: Map<string, Dec>;
  /** Keyed "bankName_accountNumber". */
  byAccount: Map<string, Dec>;
  byMerchant: Map<string, Dec>;
  byDay: Map<LocalDate, Dec>;
}

export const NO_REFUNDS = (): RefundNetting => ({ total: ZERO, byCategory: new Map(), byAccount: new Map(), byMerchant: new Map(), byDay: new Map() });

/**
 * refundNetting: the refunds (INCOME + DEDUCT_SPENT) in [rows] (the scoped list, all types)
 * to net off a spend view, by their budget category (rolled up through [parentOf]; skipped
 * outside [categoryFilter]), account, merchant and day. [amountOf] gives a refund in the
 * view's currency, or null to skip it.
 */
export async function refundNetting(
  rows: readonly WithSplits[],
  filter: TypeFilter,
  categoryFilter: ReadonlySet<string> | null,
  parentOf: ReadonlyMap<string, string>,
  amountOf: (tx: TransactionRow) => Promise<Dec | null> | Dec | null,
): Promise<RefundNetting> {
  const out = NO_REFUNDS();
  if (!netsRefunds(filter)) return out;
  const add = <K>(map: Map<K, Dec>, key: K, amount: Dec) => map.set(key, (map.get(key) ?? ZERO).plus(amount));
  for (const tw of rows) {
    const tx = forTotals(tw.transaction);
    if (tx == null) continue;
    if (tx.transactionType !== INCOME || tx.budgetImpactType !== DEDUCT_SPENT) continue;
    const rawCategory = (tx.budgetCategory ?? "") || "Others";
    if (categoryFilter != null && !categoryFilter.has(rawCategory)) continue;
    const amount = await amountOf(tx);
    if (amount == null || !amount.greaterThan(0)) continue;
    out.total = out.total.plus(amount);
    add(out.byCategory, parentOf.get(rawCategory) ?? rawCategory, amount);
    add(out.byAccount, `${tx.bankName}_${tx.accountNumber}`, amount);
    add(out.byMerchant, tx.merchantName, amount);
    add(out.byDay, toLocalDate(tx.dateTime), amount);
  }
  return out;
}

export interface CategoryTotal { name: string; amount: Dec; percentage: number; transactionCount: number }
export interface MerchantTotal { name: string; amount: Dec; transactionCount: number; isSubscription: boolean }

export interface AnalyticsSummary {
  total: Dec;
  /** Rows counted in [total] (in unified mode, those that converted). */
  transactionCount: number;
  average: Dec;
  categories: CategoryTotal[];
  /** The ten largest. */
  merchants: MerchantTotal[];
  /** The refund netted off [total], when it leaves the category bars above it; else zero. */
  refundNettedFromTotal: Dec;
  availableCategories: string[];
  /** The rows behind [total], cut to what counts: the trend and heatmap read them. */
  rows: TransactionRow[];
  /** The refunds netted off a spend view, by day (empty for other views). */
  refundsByDay: Map<LocalDate, Dec>;
}

/**
 * The pure part of AnalyticsViewModel.uiState for one view. [scoped] is the window's rows,
 * already scoped ([analyticsScope]) and, in native mode, of the view's currency only.
 * [amountOf] is identity in native mode, a conversion in unified mode (null = no rate,
 * left out). [parentOf] should already exclude a filtered sub-category, as the app does.
 */
export async function analyticsSummary(args: {
  scoped: readonly WithSplits[];
  filter: TypeFilter;
  categoryFilter: string | null;
  categories: readonly CategoryRow[];
  amountOf: (tx: TransactionRow, amount: Dec) => Promise<Dec | null> | Dec | null;
  unified: boolean;
}): Promise<AnalyticsSummary> {
  const { scoped, filter, categories, amountOf, unified } = args;
  const parentOf = new Map(parentNameOf(categories));
  if (args.categoryFilter != null) parentOf.delete(args.categoryFilter);
  const rows = analyticsRowsFor(scoped, filter);
  const categoryKeys = (tw: WithSplits) => [...amountByCategory(tw).keys()].map((k) => k || "Others");
  const availableCategories = [...new Set(rows.flatMap(categoryKeys))].sort();
  const filterSet = args.categoryFilter == null ? null : expandWithChildren(categories, [args.categoryFilter]);
  const filtered = filterSet == null ? rows : rows.filter((tw) => categoryKeys(tw).some((k) => filterSet.has(k)));
  const txs = filtered.map((tw) => tw.transaction);

  let total = ZERO;
  let counted = 0;
  for (const tx of txs) {
    const a = unified ? await amountOf(tx, dec(tx.amount)) : dec(tx.amount);
    if (a == null) continue;
    total = total.plus(a);
    counted++;
  }
  const count = unified ? counted : txs.length;

  const amounts = new Map<string, Dec>();
  const counts = new Map<string, number>();
  for (const tw of filtered) {
    for (const [category, amount] of amountByCategory(tw)) {
      const name = parentOf.get(category || "Others") ?? (category || "Others");
      const converted = unified ? await amountOf(tw.transaction, amount) : amount;
      if (converted == null) continue;
      amounts.set(name, (amounts.get(name) ?? ZERO).plus(converted));
      counts.set(name, (counts.get(name) ?? 0) + 1);
    }
  }
  const refunds = await refundNetting(scoped, filter, filterSet, parentOf, (tx) => (unified ? amountOf(tx, dec(tx.amount)) : dec(tx.amount)));
  for (const [category, refund] of refunds.byCategory) amounts.set(category, netOf(amounts.get(category) ?? ZERO, refund));
  if (netsRefunds(filter)) total = netOf(total, refunds.total);

  const hundred = dec("100");
  const sorted = <T extends { amount: Dec }>(items: T[]) =>
    items.map((it, i) => [it, i] as const).sort((a, b) => b[0].amount.comparedTo(a[0].amount) || a[1] - b[1]).map(([it]) => it);
  const categoryRows = sorted([...amounts].map(([name, amount]) => ({
    name,
    amount,
    // (amount / total, 4 places HALF_UP) × 100 as a Kotlin Float, capped at 100.
    percentage: total.greaterThan(0) ? Math.min(100, Math.fround(Number(divideToScale(amount, total, 4, "HALF_UP").times(hundred).toFixed()))) : 0,
    transactionCount: counts.get(name) ?? 0,
  })));
  const categorySum = categoryRows.reduce((s, c) => s.plus(c.amount), ZERO);
  const refundNettedFromTotal = refunds.total.greaterThan(0) && categorySum.greaterThan(total) ? refunds.total : ZERO;

  const byMerchant = new Map<string, TransactionRow[]>();
  for (const tx of txs) byMerchant.set(tx.merchantName, [...(byMerchant.get(tx.merchantName) ?? []), tx]);
  const merchants: MerchantTotal[] = [];
  for (const [name, list] of byMerchant) {
    let gross = ZERO, n = 0;
    for (const tx of list) {
      const a = unified ? await amountOf(tx, dec(tx.amount)) : dec(tx.amount);
      if (a == null) continue;
      gross = gross.plus(a);
      n++;
    }
    merchants.push({ name, amount: netOf(gross, refunds.byMerchant.get(name)), transactionCount: n, isSubscription: list.some((t) => t.isRecurring) });
  }

  return {
    total,
    transactionCount: count,
    average: count > 0 ? divideToScale(total, dec(String(count)), 2, "HALF_UP") : ZERO,
    categories: categoryRows,
    merchants: sorted(merchants).slice(0, 10),
    refundNettedFromTotal,
    availableCategories,
    rows: txs,
    refundsByDay: refunds.byDay,
  };
}

export type TrendBucket = "DAY" | "MONTH" | "YEAR";
export interface TrendPoint { date: LocalDate; amount: Dec }

/**
 * AnalyticsViewModel.calculateSpendingTrend: [rows]' amounts per day, month or year from
 * [start] to [end] (never past [today]), each bucket less the refunds that landed in it and
 * floored at zero. The app's "All time" starts at the first row's month when that is later.
 * [amountOf] gives a row in the view's currency, or null to leave it out (no rate).
 *
 * The app adds a bucket's amounts as Doubles; here they stay exact decimals.
 */
export async function spendingTrend(args: {
  rows: readonly TransactionRow[];
  refundsByDay: ReadonlyMap<LocalDate, Dec>;
  start: LocalDate;
  end: LocalDate;
  today: LocalDate;
  bucket: TrendBucket;
  amountOf: (tx: TransactionRow) => Promise<Dec | null> | Dec | null;
}): Promise<TrendPoint[]> {
  const { bucket } = args;
  const keyOf = (d: LocalDate) => (bucket === "DAY" ? d : bucket === "MONTH" ? `${d.slice(0, 7)}-01` : `${d.slice(0, 4)}-01-01`);
  const amounts = new Map<LocalDate, Dec>();
  for (const tx of args.rows) {
    const a = await args.amountOf(tx);
    if (a == null) continue;
    const k = keyOf(toLocalDate(tx.dateTime));
    amounts.set(k, (amounts.get(k) ?? ZERO).plus(a));
  }
  const refunds = new Map<LocalDate, Dec>();
  for (const [day, r] of args.refundsByDay) {
    if (day < args.start || day > args.end) continue;
    refunds.set(keyOf(day), (refunds.get(keyOf(day)) ?? ZERO).plus(r));
  }
  const last = args.end < args.today ? args.end : args.today;
  const out: TrendPoint[] = [];
  for (let k = keyOf(args.start); k <= keyOf(last); k = nextBucket(k, bucket)) {
    out.push({ date: k, amount: netOf(amounts.get(k) ?? ZERO, refunds.get(k)) });
  }
  return out;
}

function nextBucket(date: LocalDate, bucket: TrendBucket): LocalDate {
  if (bucket === "DAY") return plusDays(date, 1);
  if (bucket === "MONTH") return `${plusMonths(date.slice(0, 7), 1)}-01`;
  return `${String(Number(date.slice(0, 4)) + 1).padStart(4, "0")}-01-01`;
}
