import { dec } from "@/core/decimal";
import { MASK, formatCurrency } from "@/core/format";

/**
 * How an activity entry reads (docs/activity-log-plan.md): "Category: Food → Travel", the merchant,
 * the amount with its currency (masked while amounts are hidden), who made it. Plain functions of
 * the entry, so the page and its tests agree.
 */

type Row = Record<string, unknown>;
export interface EntryLike {
  kind: string; action: string; tbl: string; label: string; fromSms: boolean; info: Row; deviceName: string | null; deviceId: string | null; undoOf: number | null;
}

const FIELDS: Record<string, string> = {
  category: "Category", description: "Note", excludedFromAnalytics: "Exclude from analytics", merchantName: "Merchant", amount: "Amount",
  transactionType: "Type", dateTime: "Date", currency: "Currency", accountNumber: "Account", bankName: "Bank", name: "Name", color: "Colour",
  isIncome: "Kind", status: "Status", remainingAmount: "Amount left", settledAt: "Settled", budgetCategory: "Budget category", profileId: "Profile",
  isRecurring: "Recurring", loanId: "Loan", groupId: "Group", reference: "Reference", personName: "Person", note: "Note",
};
const TABLES: Record<string, string> = {
  transactions: "Transaction", categories: "Category", loans: "Loan", people: "Person", budgets: "Budget", goals: "Goal", subscriptions: "Subscription",
  tags: "Tag", rules: "Rule", recurring_transactions: "Recurring entry", people_groups: "Group", cards: "Card", account_balances: "Account",
};
/** Money and the like stay masked while amounts are hidden. */
const MONEYISH = /amount|balance|limit|total|contribution|price/i;

/** "merchantName" → "Merchant name", for a field this list doesn't name. */
export const fieldLabel = (k: string) => FIELDS[k] ?? k.replace(/([a-z0-9])([A-Z])/g, "$1 $2").toLowerCase().replace(/^./, (c) => c.toUpperCase());
export const tableLabel = (tbl: string) => TABLES[tbl] ?? tbl.replaceAll("_", " ").replace(/^./, (c) => c.toUpperCase());

const isAmount = (v: unknown): v is string | number => (typeof v === "string" || typeof v === "number") && /^-?\d+(\.\d+)?$/.test(String(v));

/** An amount in its currency, or the mask. Never without its currency: null when the currency isn't known. */
export function money(hidden: boolean, amount: unknown, currency: unknown): string | null {
  if (!isAmount(amount) || typeof currency !== "string" || !currency) return null;
  return hidden ? MASK : formatCurrency(dec(String(amount)), currency);
}

/** One value of a field, as a person reads it. */
export function valueText(hidden: boolean, field: string, v: unknown, currency: unknown): string {
  if (v === null || v === undefined || v === "") return "none";
  if (MONEYISH.test(field) && isAmount(v)) return money(hidden, v, currency) ?? (hidden ? MASK : "a different amount");
  if (field === "isIncome") return v ? "Income" : "Expense";
  if (typeof v === "boolean") return v ? "on" : "off";
  if (field === "dateTime" || field === "settledAt") return String(v).replace("T", " ").slice(0, 16);
  if (typeof v === "object") return "changed";
  const t = String(v);
  return t.length > 40 ? `${t.slice(0, 39)}…` : t;
}

/** "Category: Food → Travel" for each changed field. */
export function changeLines(hidden: boolean, info: Row): string[] {
  const fields = (info.fields ?? {}) as Record<string, [unknown, unknown]>;
  return Object.entries(fields).map(([k, [b, a]]) => k === "color" ? "Colour changed"
    : `${fieldLabel(k)}: ${valueText(hidden, k, b, info.currency)} → ${valueText(hidden, k, a, info.currency)}`);
}

const count = (n: unknown, one: string, many = `${one}s`) => {
  const x = typeof n === "number" ? n : 0;
  return `${x.toLocaleString("en-IN")} ${x === 1 ? one : many}`;
};

/** A loan's settle or reopen, as a person says it; null for any other loan change. */
function loanTitle(hidden: boolean, info: Row): { title: string; note: string | null } | null {
  const fields = (info.fields ?? {}) as Record<string, [unknown, unknown]>;
  const status = fields.status;
  if (!status) return null;
  const left = fields.remainingAmount;
  if (status[1] === "SETTLED" && status[0] !== "SETTLED") {
    const owed = left ? money(hidden, left[0], info.currency) : null;
    return { title: info.byRepayment === true ? "Paid off" : "Settled up", note: owed && !isZero(left![0]) ? `${owed} was still owed` : null };
  }
  if (status[0] === "SETTLED" && status[1] !== "SETTLED") {
    const owed = left ? money(hidden, left[1], info.currency) : null;
    return { title: "Opened again", note: owed ? `${owed} owed` : null };
  }
  return null;
}
const isZero = (v: unknown) => isAmount(v) && dec(String(v)).isZero();

export interface EntryText {
  /** The headline: what happened. */
  title: string;
  /** What it happened to: the merchant or name, and what kind of row. */
  subject: string;
  /** The amount with its currency, when the entry is a transaction's. */
  amount: string | null;
  /** More about it: what else moved. */
  note: string | null;
  /** Who: a phone's name, "Website", or "Import". */
  by: string;
  /** The dot's colour: add, change or delete. */
  dot: "add" | "change" | "delete" | "bulk";
}

export function entryText(hidden: boolean, e: EntryLike): EntryText {
  const tx = e.tbl === "transactions";
  const by = e.deviceName ?? (e.action === "imported" ? "Import" : e.deviceId ? "A phone" : "Website");
  const amount = tx ? money(hidden, e.info.amount, e.info.currency) : null;
  const subject = e.kind === "bulk" ? "" : tx ? e.label || "Transaction" : `${tableLabel(e.tbl)}${e.label ? ` · ${e.label}` : ""}`;
  const followers = typeof e.info.followers === "number" && e.info.followers > 0 ? e.info.followers : 0;
  let title: string;
  let note: string | null = null;
  switch (e.action) {
    case "added": title = tx && e.fromSms ? "Added from SMS" : e.tbl === "account_balances" ? "Account added" : "Added"; break;
    case "trashed": title = "Moved to trash"; break;
    case "restored": title = "Restored from trash"; break;
    case "deleted": title = "Deleted"; break;
    case "synced": title = e.info.first ? `First sync: ${count(e.info.rows, "change")}` : `Synced ${count(e.info.rows, "change")} at once`;
      note = typeof e.info.transactions === "number" && e.info.transactions > 0 ? `${count(e.info.transactions, "transaction")} among them` : null; break;
    case "imported": title = typeof e.info.transactions === "number" && e.info.transactions > 0 ? `Backup imported: ${count(e.info.transactions, "transaction")}` : "Account started";
      note = "Earlier changes can't be undone after this."; break;
    default: {
      const loan = e.tbl === "loans" ? loanTitle(hidden, e.info) : null;
      if (loan) { title = loan.title; note = loan.note; break; }
      const lines = changeLines(hidden, e.info);
      title = lines.length ? lines.join("; ") : "Changed";
    }
  }
  if (followers && e.kind !== "bulk") {
    note = e.tbl === "categories" ? `And ${count(followers, "row")} that named it` : tx ? `And ${count(followers, "linked row")} (balances, money back)` : `And ${count(followers, "linked row")}`;
  }
  if (e.undoOf !== null) title = `Undo · ${title}`;
  const dot = e.kind === "add" || e.kind === "change" || e.kind === "delete" ? e.kind : "bulk";
  return { title, subject, amount, note, by, dot };
}

/** What the Undo (or Redo) dialog says will happen. */
export function undoText(e: EntryLike, redo: boolean): string {
  const tx = e.tbl === "transactions";
  const name = e.label ? `“${e.label}”` : "it";
  // Only moving a transaction in or out of the trash moves a balance; a field change moves nothing else.
  const moves = tx && (e.action === "added" || e.action === "restored" || e.action === "trashed");
  const back = moves ? " Its account balance and anything linked to it follow, here and on your phone at its next sync." : " Your phone gets it at its next sync.";
  const loan = e.label ? `The loan with ${e.label}` : "The loan";
  if (redo) return e.tbl === "loans" ? `${loan} is settled again, as Settle up does.${back}` : `This makes the change again, as a new change made now.${back}`;
  if (e.tbl === "loans") return `${loan} opens again. What is still owed is worked out from its repayments as they are now, as your phone does.${back}`;
  switch (e.action) {
    case "added": case "restored": return `${name} moves to the trash, as Move to trash does. You can restore it from Trash, or Redo here.${back}`;
    case "trashed": return `${name} comes back from the trash, as Restore does.${back}`;
    default: {
      const fields = Object.keys((e.info.fields ?? {}) as Row).map((k) => fieldLabel(k).toLowerCase());
      const what = e.tbl === "categories" && fields.includes("name") ? `${fields.join(", ")} (every transaction, budget and rule that names it too)` : fields.join(", ");
      return `The ${what} of ${name} go${fields.length === 1 ? "es" : ""} back to what ${fields.length === 1 ? "it was" : "they were"}. Nothing else changes.${back}`;
    }
  }
}
