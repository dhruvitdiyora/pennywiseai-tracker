/**
 * java.time's LocalDate and LocalDateTime, as the plain strings the database gives.
 *
 * A date is "YYYY-MM-DD". A local date-time is stored without a zone, as on the phone;
 * it may come as "YYYY-MM-DDTHH:MM[:SS[.fraction]]" (a backup) or with a space (Postgres).
 * [localDateTime] turns either into one fixed-width form, so comparing two of them as
 * strings compares them as times. Pure integer arithmetic: no clock, no time zone.
 */

export type LocalDate = string;
/** "YYYY-MM-DDTHH:MM:SS.ffffff", always this width. */
export type LocalDateTime = string;

const DATE_TIME = /^(\d{4})-(\d\d)-(\d\d)[T ](\d\d):(\d\d)(?::(\d\d)(?:\.(\d{1,9}))?)?$/;

/** Either stored form as the fixed-width form. Digits past a microsecond are cut. */
export function localDateTime(value: string): LocalDateTime {
  const m = DATE_TIME.exec(value);
  if (!m) throw new Error("not a local date-time");
  const [, y, mo, d, h, mi, s = "00", frac = ""] = m;
  return `${y}-${mo}-${d}T${h}:${mi}:${s}.${frac.slice(0, 6).padEnd(6, "0")}`;
}

/** LocalDateTime.toLocalDate. */
export const toLocalDate = (dateTime: string): LocalDate => localDateTime(dateTime).slice(0, 10);

/** date.atStartOfDay(). */
export const startOfDay = (date: LocalDate): LocalDateTime => `${date}T00:00:00.000000`;
/** date.atTime(23, 59, 59): the end the app's date-range queries use. */
export const endOfDaySeconds = (date: LocalDate): LocalDateTime => `${date}T23:59:59.000000`;
/** date.atTime(LocalTime.MAX), to a microsecond (all a stored time holds). */
export const endOfDay = (date: LocalDate): LocalDateTime => `${date}T23:59:59.999999`;

export interface Ymd { year: number; month: number; day: number }

export function parseDate(date: LocalDate): Ymd {
  const m = /^(\d{4})-(\d\d)-(\d\d)$/.exec(date);
  if (!m) throw new Error("not a date");
  const ymd = { year: +m[1]!, month: +m[2]!, day: +m[3]! };
  if (ymd.month < 1 || ymd.month > 12 || ymd.day < 1 || ymd.day > lengthOfMonth(ymd.year, ymd.month)) throw new Error("not a date");
  return ymd;
}

export const formatDate = ({ year, month, day }: Ymd): LocalDate =>
  `${String(year).padStart(4, "0")}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;

export const isLeapYear = (year: number) => (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;

export function lengthOfMonth(year: number, month: number): number {
  if (month === 2) return isLeapYear(year) ? 29 : 28;
  return [4, 6, 9, 11].includes(month) ? 30 : 31;
}

/** Days since 1970-01-01 (LocalDate.toEpochDay). */
export function toEpochDay(date: LocalDate): number {
  const { year, month, day } = parseDate(date);
  // Howard Hinnant's days_from_civil.
  const y = month <= 2 ? year - 1 : year;
  const era = Math.floor(y / 400);
  const yoe = y - era * 400;
  const mp = (month + 9) % 12;
  const doy = Math.floor((153 * mp + 2) / 5) + day - 1;
  const doe = yoe * 365 + Math.floor(yoe / 4) - Math.floor(yoe / 100) + doy;
  return era * 146097 + doe - 719468;
}

export function ofEpochDay(days: number): LocalDate {
  const z = days + 719468;
  const era = Math.floor(z / 146097);
  const doe = z - era * 146097;
  const yoe = Math.floor((doe - Math.floor(doe / 1460) + Math.floor(doe / 36524) - Math.floor(doe / 146096)) / 365);
  const doy = doe - (365 * yoe + Math.floor(yoe / 4) - Math.floor(yoe / 100));
  const mp = Math.floor((5 * doy + 2) / 153);
  const day = doy - Math.floor((153 * mp + 2) / 5) + 1;
  const month = mp < 10 ? mp + 3 : mp - 9;
  return formatDate({ year: yoe + era * 400 + (month <= 2 ? 1 : 0), month, day });
}

export const plusDays = (date: LocalDate, days: number): LocalDate => ofEpochDay(toEpochDay(date) + days);
export const daysBetween = (from: LocalDate, to: LocalDate): number => toEpochDay(to) - toEpochDay(from);

/** ISO day of week: 1 = Monday … 7 = Sunday. */
export const dayOfWeek = (date: LocalDate): number => ((((toEpochDay(date) + 3) % 7) + 7) % 7) + 1;

export const MONDAY = 1, THURSDAY = 4, FRIDAY = 5, SATURDAY = 6, SUNDAY = 7;

/** A YearMonth as "YYYY-MM". */
export type YearMonth = string;

export const yearMonthOf = (date: LocalDate): YearMonth => date.slice(0, 7);

export function plusMonths(ym: YearMonth, months: number): YearMonth {
  const [y, m] = ym.split("-").map(Number) as [number, number];
  const index = y * 12 + (m - 1) + months;
  return `${String(Math.floor(index / 12)).padStart(4, "0")}-${String((index % 12) + 1).padStart(2, "0")}`;
}

/** YearMonth.atDay(day). */
export function atDay(ym: YearMonth, day: number): LocalDate {
  const [y, m] = ym.split("-").map(Number) as [number, number];
  return formatDate({ year: y, month: m, day });
}

/** YearMonth.atEndOfMonth(). */
export function atEndOfMonth(ym: YearMonth): LocalDate {
  const [y, m] = ym.split("-").map(Number) as [number, number];
  return formatDate({ year: y, month: m, day: lengthOfMonth(y, m) });
}

export const minDate = (a: LocalDate, b: LocalDate) => (a <= b ? a : b);
