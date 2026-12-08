/**
 * Converting between currencies with the stored exchange rates, and one figure from many.
 *
 * - [rateConverter] ports `CurrencyConversionService.convertAmountOrNull`
 *   (`data/currency/CurrencyConversionService.kt`) for a server that never fetches: the
 *   same currency (case ignored) comes back unchanged; otherwise amount × the stored rate
 *   for exactly that pair, rounded HALF_UP to the target's digits ([digits]). A pair with
 *   no stored rate is null: the amount is left out, never counted at face value. On the
 *   phone a missing pair is first fetched from the internet; the server has only the backup.
 *   The phone's expiry rules don't apply: a backup's rate is the last one the phone had,
 *   which is what the phone falls back to as well.
 * - [convertedEstimate] ports `convertedEstimate` (`data/ledger/PeriodTotals.kt`).
 */
import { type Dec, ZERO, dec, setScale } from "./decimal";
import { localDateTime } from "./dates";
import { digits } from "./minor-units";
import type { RateRow } from "./rows";

/** An amount in [from] as [to], or null when the pair has never had a rate. */
export type Convert = (amount: Dec, from: string, to: string) => Promise<Dec | null> | Dec | null;

/**
 * A [Convert] over stored rates. The table holds one row per pair on the phone (a unique
 * index); should two arrive, the newest `updatedAt`, then the higher id, wins.
 */
export function rateConverter(rates: readonly RateRow[]): (amount: Dec, from: string, to: string) => Dec | null {
  const byPair = new Map<string, RateRow>();
  for (const r of rates) {
    const key = `${r.fromCurrency}\u0000${r.toCurrency}`;
    const held = byPair.get(key);
    const newer = !held || localDateTime(r.updatedAt) > localDateTime(held.updatedAt) ||
      (localDateTime(r.updatedAt) === localDateTime(held.updatedAt) && r.sourceId > held.sourceId);
    if (newer) byPair.set(key, r);
  }
  return (amount, from, to) => {
    if (from.toUpperCase() === to.toUpperCase()) return amount;
    const row = byPair.get(`${from}\u0000${to}`);
    if (!row) return null;
    return setScale(amount.times(dec(row.rate)), digits(to), "HALF_UP");
  };
}

/** Several currencies' amounts as one figure; [leftOut] had no rate and isn't in [total]. */
export interface ConvertedEstimate {
  currency: string;
  total: Dec;
  leftOut: Map<string, Dec>;
}

/** convertedEstimate: each amount converted into [target] and added, or listed as left out. */
export async function convertedEstimate(byCurrency: Map<string, Dec>, target: string, convert: Convert): Promise<ConvertedEstimate> {
  let total = ZERO;
  const leftOut = new Map<string, Dec>();
  for (const [currency, amount] of byCurrency) {
    const converted = currency.toUpperCase() === target.toUpperCase() ? amount : await convert(amount, currency, target);
    if (converted == null) leftOut.set(currency, amount);
    else total = total.plus(converted);
  }
  return { currency: target, total, leftOut };
}
