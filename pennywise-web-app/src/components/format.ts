/** Dates as the phone stored them (local, no zone), shown without shifting to another zone. */
const at = (local: string) => new Date(`${local.replace(" ", "T").slice(0, 19)}Z`);

export const formatDay = (local: string) => new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" }).format(at(local.length === 10 ? `${local}T00:00:00` : local));
export const formatDayTime = (local: string) => new Intl.DateTimeFormat("en-GB", { dateStyle: "medium", timeStyle: "short", timeZone: "UTC" }).format(at(local));
export const formatMonth = (date: string) => new Intl.DateTimeFormat("en-GB", { month: "short", year: "numeric", timeZone: "UTC" }).format(at(`${date.slice(0, 10)}T00:00:00`));
/** "November". */
export const formatMonthName = (date: string) => new Intl.DateTimeFormat("en-GB", { month: "long", timeZone: "UTC" }).format(at(`${date.slice(0, 10)}T00:00:00`));
export const formatShortDay = (date: string) => new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", timeZone: "UTC" }).format(at(`${date.slice(0, 10)}T00:00:00`));

/** A moment (an ISO time with its zone) in [timeZone], or the viewer's own without one; "UTC" is said, as it's nobody's clock. */
export const formatInstant = (iso: string, dayOnly = false, timeZone?: string) =>
  new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", ...(dayOnly ? {} : { hour: "2-digit", minute: "2-digit" }), timeZone }).format(new Date(iso))
  + (timeZone === "UTC" && !dayOnly ? " UTC" : "");

export const TYPE_LABELS: Record<string, string> = {
  ALL: "All types", INCOME: "Income", EXPENSE: "Expense", CREDIT: "Card spend", SPENDING: "Spending (expense and card)",
  TRANSFER: "Transfer", INVESTMENT: "Investment",
};
/** A row's own type, in a few words. */
export const typeName = (type: string) => (type === "CREDIT" ? "Card spend" : TYPE_LABELS[type] ?? type);

/** "+" for money in, "−" for money out, nothing for money that only moved. */
export const signOf = (type: string) => (type === "INCOME" ? "+" : type === "EXPENSE" || type === "CREDIT" ? "−" : "");

export type Params = Record<string, string | string[] | undefined>;

/** The page's URL with some params changed (null drops one); page resets unless set. */
export function hrefWith(path: string, sp: Params, changes: Record<string, string | null>): string {
  const q = new URLSearchParams();
  for (const [k, v] of Object.entries(sp)) {
    const one = Array.isArray(v) ? v[0] : v;
    if (one != null && one !== "" && k !== "page") q.set(k, one);
  }
  for (const [k, v] of Object.entries(changes)) {
    if (v == null || v === "") q.delete(k);
    else q.set(k, v);
  }
  const s = q.toString();
  return s ? `${path}?${s}` : path;
}

/** The time of day of a local date-time ("17:30"). */
export const formatTime = (local: string) => new Intl.DateTimeFormat("en-GB", { hour: "2-digit", minute: "2-digit", timeZone: "UTC" }).format(at(local));

/** A day heading relative to [today] (both "YYYY-MM-DD…"): Today, Yesterday, or "Sat, 6 Dec". */
export function dayHeading(date: string, today: string): string {
  const d = date.slice(0, 10), t = today.slice(0, 10);
  if (d === t) return "Today";
  const y = new Date(`${t}T00:00:00Z`);
  y.setUTCDate(y.getUTCDate() - 1);
  if (d === y.toISOString().slice(0, 10)) return "Yesterday";
  const sameYear = d.slice(0, 4) === t.slice(0, 4);
  return new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", month: "short", ...(sameYear ? {} : { year: "numeric" }), timeZone: "UTC" }).format(at(`${d}T00:00:00`));
}

/** The app's greeting, by the hour on the person's own clock (GreetingCard.kt). */
export const greeting = (hour: number) =>
  (hour >= 5 && hour <= 11 ? "Good morning" : hour >= 12 && hour <= 16 ? "Good afternoon" : hour >= 17 && hour <= 21 ? "Good evening" : "Good night");
