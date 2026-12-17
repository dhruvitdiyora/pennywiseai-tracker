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
  // An account's settings, and a balance set by hand.
  balance: "Balance", openingBalance: "Opening balance", alias: "Name", isHidden: "Hidden", isArchived: "Archived", accountGroup: "Group",
  includeInNetWorth: "In net worth", creditLimit: "Card limit", statementDay: "Statement day", cardDueDay: "Due day", cardBillAmount: "Bill amount",
  lowBalanceThreshold: "Low-balance alert", accountNote: "Note", accountType: "Type", isCustomRate: "Set by you", rate: "Rate",
};
/** Fields whose values mean nothing to read: only that they changed. */
const CHANGED_ONLY: Record<string, string> = { color: "Colour changed", accountIcon: "Icon changed", colorHex: "Colour changed", avatar: "Picture changed" };
const TABLES: Record<string, string> = {
  transactions: "Transaction", categories: "Category", loans: "Loan", people: "Person", budgets: "Budget", goals: "Goal", subscriptions: "Subscription",
  tags: "Tag", rules: "Rule", recurring_transactions: "Recurring entry", people_groups: "Group", cards: "Card", account_balances: "Account",
  merchant_mappings: "Merchant category", merchant_aliases: "Merchant name", transaction_groups: "Trip", profiles: "Profile", exchange_rates: "Exchange rate",
};
/** A plain line's words: something the person changed that has none of its own. */
const PLAIN: Record<string, string> = {
  preferences: "Settings changed", budget_categories: "Budget categories changed", people_group_members: "Group members changed",
  loan_events: "EMI plan changes", card_spend_goals: "Card reward goals changed", goal_contributions: "Goal savings changed",
};
const LINK_TABLES = new Set(["transaction_splits", "transaction_tag_cross_refs", "loan_shares", "refund_links", "people_group_bills", "borrowed_bills", "trip_exclusions"]);
/** What followed a transaction's change, in one line each. */
const ALSO: Record<string, string> = { balance: "Account balance updated too", moneyBack: "Money back updated too", loan: "Loan updated too" };
/** Money and the like stay masked while amounts are hidden. */
const MONEYISH = /amount|balance|limit|threshold|total|contribution|price/i;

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
  return Object.entries(fields).map(([k, [b, a]]) => CHANGED_ONLY[k]
    ?? `${fieldLabel(k)}: ${valueText(hidden, k, b, info.currency)} → ${valueText(hidden, k, a, info.currency)}`);
}

/** A transaction's links, one phrase each: "Split into 3 categories", "Tags: +Trip −Work", "Money back linked: ₹200". */
export function linkLines(hidden: boolean, info: Row): string[] {
  const l = (info.links ?? {}) as Row;
  const out: string[] = [];
  const m = (amount: unknown, currency: unknown) => money(hidden, amount, currency);
  if (typeof l.splits === "number") out.push(l.splits > 0 ? `Split into ${count(l.splits, "category", "categories")}` : "Category split removed");
  const added = Array.isArray(l.tagsAdded) ? l.tagsAdded.map((x) => `+${String(x)}`) : [];
  const removed = Array.isArray(l.tagsRemoved) ? l.tagsRemoved.map((x) => `−${String(x)}`) : [];
  if (added.length || removed.length) out.push(`Tags: ${[...added, ...removed].join(" ")}`);
  if (typeof l.people === "number") out.push(l.people > 0 ? `Split with ${count(l.people, "person", "people")}` : "Split with people removed");
  if (Array.isArray(l.moneyBack)) {
    for (const linked of [true, false]) {
      const amounts = (l.moneyBack as Row[]).filter((x) => x.linked === linked).map((x) => m(x.amount, info.currency) ?? "");
      if (amounts.length) out.push(`Money back ${linked ? "linked" : "unlinked"}${amounts.every(Boolean) ? `: ${amounts.join(", ")}` : ""}`);
    }
  }
  if (Array.isArray(l.goals)) {
    for (const g of l.goals as Row[]) {
      const name = g.name ? `“${String(g.name)}”` : "a goal";
      const amount = m(g.amount, g.currency);
      out.push(g.removed ? `Taken off ${name}` : `Counted toward ${name}${amount ? `: ${amount}` : ""}`);
    }
  }
  const group = l.group as Row | undefined;
  if (group) out.push(group.removed ? "Group split removed" : `Split with group${group.name ? ` “${String(group.name)}”` : ""}`);
  const paid = l.paidBy as Row | undefined;
  if (paid) { const a = m(paid.amount, info.currency); out.push(paid.removed ? "No longer paid by someone else" : `Paid by someone else${a ? `: ${a}` : ""}`); }
  const trip = l.trip as Row | undefined;
  if (trip) out.push(`${trip.left ? "Left out of" : "Back in"} trip${trip.name ? ` “${String(trip.name)}”` : ""}`);
  return out;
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
    // Paid off: the repayment cleared it, nothing was forgiven, so no "still owed".
    if (info.byRepayment === true) return { title: "Paid off", note: null };
    return { title: "Settled up", note: owed && !isZero(left![0]) ? `${owed} was still owed` : null };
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
  const plain = e.info.plain === true;
  const subject = e.kind === "bulk" || plain ? "" : tx ? e.label || "Transaction" : `${tableLabel(e.tbl)}${e.label ? ` · ${e.label}` : ""}`;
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
    case "took_over": {
      const from = Array.isArray(e.info.from) ? e.info.from.map(String).filter(Boolean) : [];
      title = `${by} took over from ${from.length ? from.join(", ") : "another phone"}`;
      note = "The other phone keeps its data and no longer syncs."; break;
    }
    case "imported": title = typeof e.info.transactions === "number" && e.info.transactions > 0 ? `Backup imported: ${count(e.info.transactions, "transaction")}` : "Account started";
      note = "Earlier changes can't be undone after this."; break;
    default: {
      if (plain) {
        title = PLAIN[e.tbl] ?? (LINK_TABLES.has(e.tbl) ? "Transaction details changed" : `${tableLabel(e.tbl)} changed`);
        break;
      }
      const loan = e.tbl === "loans" ? loanTitle(hidden, e.info) : null;
      if (loan) { title = loan.title; note = loan.note; break; }
      const lines = [...changeLines(hidden, e.info), ...linkLines(hidden, e.info)];
      title = lines.length ? lines.join("; ") : "Changed";
    }
  }
  // What followed, as a person says it; a bare count of rows means nothing to them, so it is said only for a rename.
  const also = Array.isArray(e.info.also) ? e.info.also.map((k) => ALSO[String(k)]).filter(Boolean) : [];
  if (also.length && e.kind !== "bulk") note = also.join(" · ");
  else if (followers && e.tbl === "categories" && e.kind !== "bulk") note = `And ${count(followers, "row")} that named it`;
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
