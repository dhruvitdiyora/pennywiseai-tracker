/**
 * Port of `utils/CurrencyFormatter.kt` (object CurrencyFormatter): `formatCurrency`,
 * `formatByCurrency`, `getCurrencySymbol`, `getSupportedCurrencies`,
 * `resolveAccountCurrency` and `getBankBaseCurrency`, with the default number style (AUTO).
 *
 * The app formats through java.text.NumberFormat for a locale chosen per currency. Those
 * outputs are reproduced here from a fixed table ([LOCALES]) instead of Intl, so they can't
 * drift with the server's ICU data; the golden test checks every currency the app knows.
 * Rounding is HALF_EVEN to the currency's digits ([digits]); a whole amount drops its
 * decimals ("₹10,000"), any other shows all of them ("₹398.60").
 *
 * Amounts are never masked here: the app's `AmountPrivacy` mask ("••••") is a screen
 * concern, applied by the caller ([MASK]). Not ported: `chartFormatter` (Double-based chart
 * labels), `maskAmountsIn`, and the RTL isolates the app adds under an RTL app language.
 */
import { type Dec, ZERO, setScale } from "./decimal";
import { digits } from "./minor-units";
import { BANK_CURRENCIES } from "./bank-currencies";

export { BANK_CURRENCIES };

export const MASK = "••••";

/** CURRENCY_SYMBOLS, in the app's order. */
const SYMBOLS: ReadonlyArray<readonly [string, string]> = [
  ["INR", "₹"], ["PKR", "Rs"], ["USD", "$"], ["EUR", "€"], ["GBP", "£"], ["AED", "AED"], ["SGD", "S$"], ["CAD", "C$"],
  ["MXN", "MX$"], ["AUD", "A$"], ["JPY", "¥"], ["CNY", "¥"], ["IRR", "﷼"], ["NPR", "₨"], ["ETB", "ብር"], ["THB", "฿"],
  ["MYR", "RM"], ["KWD", "KD"], ["KRW", "₩"], ["IDR", "Rp"], ["NGN", "₦"], ["TZS", "TSh"], ["BRL", "R$"], ["EGP", "E£"], ["JOD", "JD"],
  ["BHD", "BD"], ["OMR", "RO"], ["LKR", "රු"], ["BDT", "৳"], ["CZK", "Kč"], ["RUB", "₽"], ["TRY", "₺"], ["MZN", "MT"],
  ["KES", "KSh"], ["SAR", "SR"], ["BYN", "Br"], ["COP", "COL$"], ["ARS", "AR$"], ["CLP", "CL$"], ["UYU", "$U"],
];
const SYMBOL = new Map(SYMBOLS);
/** The currencies the app offers, in its order. */
export const CURRENCIES: readonly string[] = SYMBOLS.map(([code]) => code);

/**
 * How java.text formats numbers in one locale: separators, digits, Indian grouping, and
 * the currency pattern around the symbol (¤) for positive and negative amounts.
 */
interface LocaleFormat {
  group: string;
  decimal: string;
  minus: string;
  /** The locale's zero digit; the other nine follow it. */
  zero: string;
  /** Groups of 2 after the first 3 (lakh, crore). */
  indian: boolean;
  /** Currency patterns with ¤ for the symbol and # for the number. */
  positive: string;
  negative: string;
}

const LATIN = { group: ",", decimal: ".", minus: "-", zero: "0", indian: false, positive: "¤#", negative: "-¤#" };

/**
 * The java.text locale data the app's locales give, as the app's JDK prints them (checked
 * by the golden test for every currency the app knows). One exception: Android's ICU groups
 * en-IN in lakhs and crores (₹12,34,567.89), which java.text on a desktop JVM can't; the phone
 * is the reference, so en-IN is Indian here.
 */
const COMMA_DECIMAL = { ...LATIN, group: ".", decimal: "," };
const LOCALES: Record<string, LocaleFormat> = {
  "en-US": LATIN, "en-GB": LATIN, "en-AE": LATIN, "en-SG": LATIN, "en-CA": LATIN, "es-MX": LATIN, "en-AU": LATIN,
  "ja-JP": LATIN, "zh-CN": LATIN, "en-PK": LATIN, "ne-NP": LATIN, "am-ET": LATIN, "th-TH": LATIN, "ms-MY": LATIN,
  "en-KW": LATIN, "ko-KR": LATIN, "en-NG": LATIN, "en-TZ": LATIN, "en-EG": LATIN, "en-JO": LATIN, "en-BH": LATIN,
  "en-OM": LATIN, "en-LK": LATIN,
  "en-IN": { ...LATIN, indian: true },
  "id-ID": COMMA_DECIMAL,
  "de-DE": { ...COMMA_DECIMAL, positive: "# ¤", negative: "-# ¤" },
  "pt-BR": { ...COMMA_DECIMAL, positive: "¤ #", negative: "-¤ #" },
  "es-AR": { ...COMMA_DECIMAL, positive: "¤ #", negative: "-¤ #" },
  "es-UY": { ...COMMA_DECIMAL, positive: "¤ #", negative: "-¤ #" },
  "es-CL": { ...COMMA_DECIMAL, positive: "¤#", negative: "¤-#" },
  // Persian digits and separators, with left-to-right marks around the sign.
  "fa-IR": { group: "٬", decimal: "٫", minus: "‎−", zero: "۰", indian: false, positive: "‎¤#", negative: "‎−‎¤#" },
};

/** CURRENCY_LOCALES: the locale each currency formats in. */
const CURRENCY_LOCALES: Record<string, string> = {
  INR: "en-IN", USD: "en-US", EUR: "de-DE", GBP: "en-GB", AED: "en-AE", SGD: "en-SG", CAD: "en-CA", MXN: "es-MX",
  AUD: "en-AU", JPY: "ja-JP", CNY: "zh-CN", PKR: "en-PK", IRR: "fa-IR", NPR: "ne-NP", ETB: "am-ET", THB: "th-TH",
  MYR: "ms-MY", KWD: "en-KW", KRW: "ko-KR", IDR: "id-ID", NGN: "en-NG", TZS: "en-TZ", BRL: "pt-BR", EGP: "en-EG", JOD: "en-JO",
  BHD: "en-BH", OMR: "en-OM", LKR: "en-LK", ARS: "es-AR", CLP: "es-CL", UYU: "es-UY",
};

const INDIAN_NOTATION_CURRENCIES = new Set(["INR", "NPR", "PKR"]);
/** EXPLICIT_SYMBOL_CURRENCIES: always symbol + plain number, whatever the locale. */
const EXPLICIT_SYMBOL_CURRENCIES = new Set(["PKR", "LKR"]);

/** groupingLocale under AUTO. */
const groupingLocale = (code: string) => (INDIAN_NOTATION_CURRENCIES.has(code) ? "en-IN" : CURRENCY_LOCALES[code] ?? "en-US");

const localeFormat = (tag: string): LocaleFormat => {
  const f = LOCALES[tag];
  if (!f) throw new Error(`no number format for ${tag}`);
  return f;
};

/** A valid ISO 4217 code (java.util.Currency.getInstance accepts it). */
function isIsoCurrency(code: string): boolean {
  if (!/^[A-Z]{3}$/.test(code)) return false;
  try {
    return Intl.supportedValuesOf("currency").includes(code);
  } catch {
    return false;
  }
}

/**
 * The platform's symbol for a currency the app has none for. Such a currency formats in
 * en-US, where java.text gives most codes as themselves (CHF, IQD); the few it draws
 * differently (HK$, NZ$ and the like) are listed.
 */
const platformSymbol = (code: string): string => EN_US_SYMBOLS[code] ?? code;
const EN_US_SYMBOLS: Record<string, string> = { HKD: "HK$", NZD: "NZ$", TWD: "NT$", ILS: "₪", VND: "₫", PHP: "₱", XAF: "FCFA", XOF: "F CFA", XCD: "EC$", XPF: "CFPF" };

/** The digits of |value| (already rounded) grouped and with the locale's separators. */
function number(value: Dec, minFraction: number, f: LocaleFormat): string {
  const [whole, fraction = ""] = value.abs().toFixed(minFraction).split(".");
  let int = whole!;
  const groups: string[] = [];
  if (int.length > 3) {
    groups.unshift(int.slice(-3));
    int = int.slice(0, -3);
    const size = f.indian ? 2 : 3;
    while (int.length > size) {
      groups.unshift(int.slice(-size));
      int = int.slice(0, -size);
    }
  }
  groups.unshift(int);
  let out = groups.join(f.group);
  if (fraction) out += f.decimal + fraction;
  if (f.zero !== "0") {
    const base = f.zero.codePointAt(0)!;
    out = out.replace(/\d/g, (d) => String.fromCodePoint(base + Number(d)));
  }
  return out;
}

/** applyFractionDigits + HALF_EVEN rounding: the rounded value and how many decimals to show. */
function rounded(amount: Dec, code: string): [Dec, number] {
  const d = digits(code);
  const r = setScale(amount, d, "HALF_EVEN");
  return [r, r.isInteger() ? 0 : d];
}

/** Java prints "-" before a negative amount that rounds to zero too. */
const isNegative = (amount: Dec) => amount.isNegative() && !amount.isZero();

/** formatAmount: the number alone, in the currency's grouping locale. */
function formatAmount(amount: Dec, code: string): string {
  const f = localeFormat(groupingLocale(code));
  const [value, minFraction] = rounded(amount, code);
  return (isNegative(amount) ? f.minus : "") + number(value, minFraction, f);
}

/**
 * spaceAfterSymbol: one rule for the gap between a leading symbol and the number, whatever the
 * locale data says: a space after a lettered symbol ("AED 15,234.50", "JD 241"), none after a
 * sign-like one ("₹54,000", "$1,250"). A trailing symbol, or a bare minus, is left as it is.
 */
export function spaceAfterSymbol(formatted: string): string {
  const digit = formatted.search(/\p{Nd}/u);
  if (digit <= 0) return formatted;
  const prefix = formatted.slice(0, digit).replace(/[\s\p{Zs}]+$/u, "");
  if (prefix === "" || prefix === "-") return formatted;
  const last = [...prefix].at(-1)!;
  return prefix + (/[\p{L}\p{Mn}\p{Mc}]/u.test(last) ? " " : "") + formatted.slice(digit);
}

/** formatCurrency(amount, currencyCode, maskIfHidden = false). */
export function formatCurrency(amount: Dec, code: string): string {
  return spaceAfterSymbol(formatCurrencyRaw(amount, code));
}

function formatCurrencyRaw(amount: Dec, code: string): string {
  if (EXPLICIT_SYMBOL_CURRENCIES.has(code)) return `${SYMBOL.get(code)}${formatAmount(amount, code)}`;
  if (!isIsoCurrency(code)) return `${SYMBOL.get(code) ?? code}${formatAmount(amount, code)}`;
  const tag = groupingLocale(code);
  const f = localeFormat(tag);
  const symbol = SYMBOL.get(code) ?? platformSymbol(code);
  const [value, minFraction] = rounded(amount, code);
  const pattern = isNegative(amount) ? f.negative : f.positive;
  return pattern.replace("¤", () => symbol).replace("#", () => number(value, minFraction, f));
}

/** Money.format(signPrefix): the sign stays on the left of the whole figure. */
const formatSigned = (amount: Dec, code: string, signPrefix: string) => `${signPrefix}${formatCurrency(amount, code)}`;

/**
 * formatByCurrency: per-currency totals, largest first, joined by " · ", each as its
 * absolute value after [signPrefix]. All zero: one zero in the first currency, else [fallbackCurrency].
 */
export function formatByCurrency(totals: Map<string, Dec>, signPrefix = "", fallbackCurrency = "INR"): string {
  const nonZero = [...totals].filter(([, a]) => !a.isZero());
  if (nonZero.length === 0) return formatSigned(ZERO, [...totals.keys()][0] ?? fallbackCurrency, signPrefix);
  return nonZero
    .map((e, i) => [e, i] as const)
    .sort((a, b) => b[0][1].abs().comparedTo(a[0][1].abs()) || a[1] - b[1])
    .map(([[c, a]]) => formatSigned(a.abs(), c, signPrefix))
    .join(" · ");
}

/** getCurrencySymbol. */
export const currencySymbol = (code: string) => SYMBOL.get(code) ?? code;

/** getSupportedCurrencies: the codes with a symbol, in the app's order. */
export const supportedCurrencies = (): string[] => SYMBOLS.map(([c]) => c);

/** getBankBaseCurrency: the bank parser's currency, INR when the app has no parser for it. */
export const bankBaseCurrency = (bankName: string | null): string => (bankName == null ? "INR" : BANK_CURRENCIES[bankName] ?? "INR");

/**
 * resolveAccountCurrency: a manual account keeps its own currency; any other takes its bank
 * parser's currency (its stored one may be the INR default), or its own with no parser.
 */
export function resolveAccountCurrency(sourceType: string | null, storedCurrency: string, bankName: string | null): string {
  if (sourceType === "MANUAL") return storedCurrency;
  return (bankName != null ? BANK_CURRENCIES[bankName] : undefined) ?? storedCurrency;
}
