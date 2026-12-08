/**
 * Decimal arithmetic with java.math.BigDecimal's results, on decimal.js.
 *
 * Every amount in src/core is a Decimal; never a JS number. Addition, subtraction and
 * multiplication are exact here, as in BigDecimal. A division always names its scale and
 * rounding mode, as BigDecimal.divide(divisor, scale, mode) does, and is rounded once from
 * the exact quotient ([divideToScale]), so it can't double-round.
 *
 * BigDecimal also carries a scale ("1.50" vs "1.5"); Decimal doesn't. Where the Kotlin
 * output depends on the scale (only formatting does), the port says how it gets it.
 */
import Decimal from "decimal.js";

/** A private Decimal class: exact for any sum or product of stored amounts. */
export const D = Decimal.clone({ precision: 1000, rounding: Decimal.ROUND_HALF_EVEN, toExpNeg: -1000, toExpPos: 1000 });
export type Dec = InstanceType<typeof D>;

export const ZERO: Dec = new D(0);

/** java.math.RoundingMode, the ones the ported code uses. */
export type RoundingMode = "HALF_UP" | "HALF_EVEN" | "DOWN";

const MODES: Record<RoundingMode, Decimal.Rounding> = {
  HALF_UP: Decimal.ROUND_HALF_UP, // ties away from zero, as Java's HALF_UP
  HALF_EVEN: Decimal.ROUND_HALF_EVEN,
  DOWN: Decimal.ROUND_DOWN,
};

/** A stored decimal string (or a Decimal) as a Decimal. Throws on anything else. */
export function dec(value: string | Dec): Dec {
  if (typeof value !== "string") return value;
  if (!/^-?\d+(\.\d+)?$/.test(value)) throw new Error("not a decimal");
  return new D(value);
}

/** BigDecimal.setScale(scale, mode). */
export function setScale(value: Dec, scale: number, mode: RoundingMode): Dec {
  return value.toDecimalPlaces(scale, MODES[mode]);
}

/** BigDecimal.divide(divisor, scale, mode): the exact quotient, rounded once. */
export function divideToScale(dividend: Dec, divisor: Dec, scale: number, mode: RoundingMode): Dec {
  if (divisor.isZero()) throw new Error("division by zero");
  const shift = new D(10).pow(scale);
  const n = dividend.times(shift);
  // Truncated quotient and its exact remainder: n = q * divisor + r, |r| < |divisor|.
  const q = n.dividedToIntegerBy(divisor);
  const r = n.minus(q.times(divisor));
  let result = q;
  if (!r.isZero()) {
    const negative = n.isNegative() !== divisor.isNegative();
    const away = negative ? q.minus(1) : q.plus(1);
    const twice = r.abs().times(2).comparedTo(divisor.abs());
    const up = mode === "DOWN" ? false : twice > 0 || (twice === 0 && (mode === "HALF_UP" || !q.mod(2).isZero()));
    if (up) result = away;
  }
  return result.dividedBy(shift);
}

/** BigDecimal.max(ZERO) / coerceAtLeast(ZERO). */
export const atLeastZero = (value: Dec): Dec => (value.isNegative() && !value.isZero() ? ZERO : value);

/** The plain digits, no exponent (BigDecimal.toPlainString, less any scale padding). */
export const plain = (value: Dec): string => value.toFixed();

/** [value] as a plain string with exactly [scale] decimals; throws if that would drop a digit. */
export function plainAtScale(value: Dec, scale: number): string {
  const out = value.toFixed(scale);
  if (!new D(out).eq(value)) throw new Error("digits lost");
  return out;
}

/** Sum of [values]. */
export const sum = (values: Iterable<Dec>): Dec => {
  let total = ZERO;
  for (const v of values) total = total.plus(v);
  return total;
};
