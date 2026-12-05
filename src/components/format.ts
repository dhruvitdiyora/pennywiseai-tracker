/** Dates as the phone stored them (local, no zone), shown without shifting to another zone. */
const at = (local: string) => new Date(`${local.replace(" ", "T").slice(0, 19)}Z`);

export const formatDay = (local: string) => new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" }).format(at(local.length === 10 ? `${local}T00:00:00` : local));
export const formatDayTime = (local: string) => new Intl.DateTimeFormat("en-GB", { dateStyle: "medium", timeStyle: "short", timeZone: "UTC" }).format(at(local));
export const formatMonth = (date: string) => new Intl.DateTimeFormat("en-GB", { month: "short", year: "numeric", timeZone: "UTC" }).format(at(`${date.slice(0, 10)}T00:00:00`));
export const formatShortDay = (date: string) => new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", timeZone: "UTC" }).format(at(`${date.slice(0, 10)}T00:00:00`));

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
