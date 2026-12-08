/**
 * Port of `shared/src/commonMain/.../domain/money/MinorUnits.kt` (object MinorUnits):
 * how many decimals a currency has, and amounts in its minor units.
 *
 * `digits` decides every rounding to a currency (conversions, split shares, formatting):
 * 3 for the dinars and rials listed, 2 for everything else, zero-decimal JPY and KRW
 * included, exactly as the app. Minor units are bigint here (Kotlin Long).
 * Not ported: `fromDouble` and `exactMinor`, which take a Double; the web app has none.
 */

export const THREE_DECIMAL_CURRENCIES: ReadonlySet<string> = new Set(["BHD", "JOD", "KWD", "LYD", "OMR", "TND"]);

/** MinorUnits.digits. */
export const digits = (currency: string): number => (THREE_DECIMAL_CURRENCIES.has(currency.toUpperCase()) ? 3 : 2);

/** MinorUnits.factor. */
export const factor = (currency: string): bigint => (digits(currency) === 3 ? 1000n : 100n);

/**
 * MinorUnits.fromPlain: "450.00" INR → 45000n. Digits past the currency's precision are
 * cut; null for anything but plain digits or a whole part past 18 − digits digits.
 */
export function fromPlain(plainAmount: string, currency: string): bigint | null {
  const d = digits(currency);
  const negative = plainAmount.startsWith("-");
  const parts = (negative ? plainAmount.slice(1) : plainAmount).split(".");
  if (parts.length > 2) return null;
  const whole = parts[0] || "0";
  const fraction = (parts[1] ?? "").padEnd(d, "0").slice(0, d);
  const allDigits = (s: string) => /^\d*$/.test(s);
  if (whole.length > 18 - d || !allDigits(whole) || !allDigits(fraction)) return null;
  const minor = BigInt(whole) * factor(currency) + BigInt(fraction || "0");
  return negative ? -minor : minor;
}

/** MinorUnits.toPlain: 1235n JOD → "1.235". */
export function toPlain(amountMinor: bigint, currency: string): string {
  const f = factor(currency);
  const sign = amountMinor < 0n ? "-" : "";
  const a = amountMinor < 0n ? -amountMinor : amountMinor;
  return `${sign}${a / f}.${(a % f).toString().padStart(digits(currency), "0")}`;
}
