/**
 * Money always carries its currency, and two currencies are never added.
 *
 * Ports `utils/Money.kt` (`Money.plus`, which throws on a currency mismatch) and
 * `utils/MoneyTotals.kt` (`Iterable.sumByCurrency`). A total over a possibly mixed
 * list is a map of currency → amount; one figure needs [convertedEstimate] first.
 */
import { type Dec, ZERO } from "./decimal";

export interface Money {
  readonly amount: Dec;
  readonly currency: string;
}

export const money = (amount: Dec, currency: string): Money => ({ amount, currency });

/** Money.plus: throws when the currencies differ (case ignored), like the app. */
export function addMoney(a: Money, b: Money): Money {
  if (a.currency.toUpperCase() !== b.currency.toUpperCase()) {
    throw new Error(`Cannot add Money in different currencies (${a.currency} + ${b.currency}); total per-currency instead`);
  }
  return { amount: a.amount.plus(b.amount), currency: a.currency };
}

/**
 * sumByCurrency: [items] bucketed by [currencyOf], each bucket summed with [addMoney].
 * Keys keep first-seen order, as Kotlin's groupBy does.
 */
export function sumByCurrency<T>(items: Iterable<T>, currencyOf: (item: T) => string, amountOf: (item: T) => Dec): Map<string, Money> {
  const out = new Map<string, Money>();
  for (const item of items) {
    const currency = currencyOf(item);
    const total = out.get(currency) ?? { amount: ZERO, currency };
    out.set(currency, addMoney(total, { amount: amountOf(item), currency }));
  }
  return out;
}

/** Adds [amount] to [map]'s entry for [key] (Kotlin's `map.merge(key, amount, BigDecimal::add)`). */
export function addTo<K>(map: Map<K, Dec>, key: K, amount: Dec): void {
  map.set(key, (map.get(key) ?? ZERO).plus(amount));
}
