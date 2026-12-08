/**
 * Port of `domain/model/BudgetCycle.kt` (object BudgetCycle): the "month" a budget cycle
 * spans when it starts on a day other than the 1st.
 *
 * A start day past the month's end (31 in February) starts on the month's last day. The
 * sentinel −1 starts on the last working day, rolling back over the weekend of
 * [weekendCountry] (Fri–Sat or Thu–Fri in the listed countries, else Sat–Sun). The app
 * reads that country from the SIM or the device; here the caller passes it (default: none,
 * a Sat–Sun weekend). A cycle is [start, end], both inclusive.
 */
import {
  type LocalDate, type YearMonth, FRIDAY, SATURDAY, SUNDAY, THURSDAY,
  atDay, atEndOfMonth, dayOfWeek, lengthOfMonth, plusDays, plusMonths, yearMonthOf,
} from "./dates";

export const MIN_START_DAY = 1;
export const MAX_START_DAY = 31;
export const DEFAULT_START_DAY = 1;
export const LAST_WORKING_DAY = -1;

export type Cycle = readonly [start: LocalDate, end: LocalDate];

export const FRIDAY_SATURDAY_WEEKEND_COUNTRIES: ReadonlySet<string> = new Set([
  "SA", "EG", "JO", "KW", "QA", "BH", "OM", "IQ", "YE", "SY", "LY", "SD", "DZ", "PS", "IL", "BD", "MV",
]);
export const THURSDAY_FRIDAY_WEEKEND_COUNTRIES: ReadonlySet<string> = new Set(["IR", "AF"]);

export const isLastWorkingDay = (value: number) => value === LAST_WORKING_DAY;

/** isWeekend: [day] is ISO (1 = Monday). */
export function isWeekend(day: number, country = ""): boolean {
  const c = country.toUpperCase();
  if (FRIDAY_SATURDAY_WEEKEND_COUNTRIES.has(c)) return day === FRIDAY || day === SATURDAY;
  if (THURSDAY_FRIDAY_WEEKEND_COUNTRIES.has(c)) return day === THURSDAY || day === FRIDAY;
  return day === SATURDAY || day === SUNDAY;
}

/** clampStartDay: 1..31, or the last-working-day sentinel. */
export const clampStartDay = (value: number): number =>
  value === LAST_WORKING_DAY ? LAST_WORKING_DAY : Math.min(Math.max(value, MIN_START_DAY), MAX_START_DAY);

export function lastWorkingDayOfMonth(ym: YearMonth, country = ""): LocalDate {
  let date = atEndOfMonth(ym);
  while (isWeekend(dayOfWeek(date), country)) date = plusDays(date, -1);
  return date;
}

export function cycleStartForMonth(ym: YearMonth, startDay: number, country = ""): LocalDate {
  const safe = clampStartDay(startDay);
  if (safe === LAST_WORKING_DAY) return lastWorkingDayOfMonth(ym, country);
  const [y, m] = ym.split("-").map(Number) as [number, number];
  return atDay(ym, Math.min(safe, lengthOfMonth(y, m)));
}

/** nextCycleStart: the first cycle start on or after the day after [reference]'s cycle began. */
export function nextCycleStart(reference: LocalDate, startDay: number, country = ""): LocalDate {
  const safe = clampStartDay(startDay);
  const ym = yearMonthOf(reference);
  const candidate = cycleStartForMonth(ym, safe, country);
  return reference >= candidate ? cycleStartForMonth(plusMonths(ym, 1), safe, country) : candidate;
}

/** currentCycle: the cycle that contains [today]. */
export function currentCycle(today: LocalDate, startDay: number, country = ""): Cycle {
  const safe = clampStartDay(startDay);
  const ym = yearMonthOf(today);
  const candidate = cycleStartForMonth(ym, safe, country);
  const start = today >= candidate ? candidate : cycleStartForMonth(plusMonths(ym, -1), safe, country);
  return [start, plusDays(nextCycleStart(start, safe, country), -1)];
}

/** previousCycle: starts a month before [cycle]'s start, ends the day before it. */
export function previousCycle(cycle: Cycle, startDay: number, country = ""): Cycle {
  const safe = clampStartDay(startDay);
  const prevStart = cycleStartForMonth(plusMonths(yearMonthOf(cycle[0]), -1), safe, country);
  return [prevStart, plusDays(cycle[0], -1)];
}

/** nextCycle. */
export function nextCycle(cycle: Cycle, startDay: number, country = ""): Cycle {
  const safe = clampStartDay(startDay);
  const nextStart = nextCycleStart(cycle[0], safe, country);
  return [nextStart, plusDays(nextCycleStart(nextStart, safe, country), -1)];
}

/** currentCycleStartYearMonth: the month the cycle containing [today] starts in. */
export function currentCycleStartYearMonth(today: LocalDate, startDay: number, country = ""): YearMonth {
  const safe = clampStartDay(startDay);
  const ym = yearMonthOf(today);
  return today >= cycleStartForMonth(ym, safe, country) ? ym : plusMonths(ym, -1);
}
