import "server-only";
import { and, desc, eq, inArray, notInArray, sql } from "drizzle-orm";
import { dec } from "@/core/decimal";
import * as s from "../db/schema";
import type { Tx } from "../import/store";
import { isLiability, isoLocal, nanosOf } from "./balances";
import type { SyncTable } from "./tables";

/**
 * What one write puts in the activity log (docs/activity-log-plan.md, "What makes an entry"): one
 * entry per thing a person did. Every synced table is one of these (the plan lists them all):
 *
 * - **listed** ([LISTED]): each row is an entry ("Added", "Category: Food → Travel", "Deleted");
 * - **accounts** (`account_balances`): one entry per account for a balance set by hand or a change
 *   of its settings, however many of its rows the phone rewrote; balance rows that follow a
 *   transaction or an SMS stay unlisted. The rows say which is which ([setByHand]);
 * - **links** ([LINKS]): category splits, tags, people shares, money back, goal contributions, group
 *   bills, bills someone else paid and trip exclusions: one entry on their transaction
 *   ("Split into 3 categories", "Tags: +Trip");
 * - **follow** ([AUTOMATIC], and [CHILD] rows whose parent is in the batch): written by the app or as
 *   part of another change, never alone;
 * - everything else a person changed shows as a plain line ("Settings changed"), so nothing they
 *   did on purpose vanishes.
 */

type Row = Record<string, unknown>;
type Version = { deleted: boolean; data: Row | null };
type Fields = Record<string, [unknown, unknown]>;

/** One written row, as `applyChanges` saw it before the batch and as it is now. */
export interface Logged { tbl: SyncTable; syncId: string; before: Version | null; after: Version }

export type Kind = "add" | "change" | "delete" | "bulk";
export type Action = "added" | "changed" | "trashed" | "restored" | "deleted" | "synced" | "imported" | "took_over";

export interface NewEntry {
  kind: Kind; action: Action; tbl: string; syncId: string | null; label: string; fromSms: boolean; info: Row;
}

/** The tables a person knows: each of their rows is an entry. */
const LISTED = new Set<string>([
  "transactions", "categories", "loans", "people", "budgets", "goals", "subscriptions", "tags", "rules",
  "recurring_transactions", "people_groups", "cards", "merchant_mappings", "merchant_aliases", "transaction_groups", "profiles",
]);
/** Rows about one transaction, and the field that names it (a phone id, or a trip exclusion's hash). */
const LINKS: Record<string, string> = {
  transaction_splits: "transactionId", transaction_tag_cross_refs: "transactionId", loan_shares: "transactionId",
  refund_links: "purchaseId", goal_contributions: "transactionId", people_group_bills: "transactionId",
  borrowed_bills: "transactionId", trip_exclusions: "transactionHash",
};
/** Written by the app itself: a rule applying, a learned reward, a month's snapshot, an SMS it couldn't read. */
const AUTOMATIC = new Set<string>(["rule_applications", "reward_hints", "budget_month_snapshots", "budget_category_month_snapshots", "unrecognized_sms"]);
/** Rows that belong to another: [parent table, the field holding its phone id]. They follow it when it is in the batch. */
const CHILD: Record<string, [string, string]> = {
  budget_categories: ["budgets", "budgetId"], people_group_members: ["people_groups", "groupId"],
  loan_events: ["subscriptions", "subscriptionId"], card_spend_goals: ["cards", "cardId"],
};

/** Bookkeeping fields: never shown as a change, and a change of only these isn't an entry. */
const QUIET = new Set(["updatedAt", "createdAt", "transactionHash", "refundedTotal", "refundLinkedTotal", "lentSharesTotal", "isDeleted", "id", "uid", "smsBody", "smsSender", "balanceAfter", "updatedAtUnix", "expiresAtUnix"]);
/** The fields a category rename rewrites on other rows. */
const RENAME_FIELDS = new Set(["category", "budgetCategory", "categoryName", "conditions", "actions", "budgetAmount", "updatedAt"]);
/** A balance row's own fields: what moves with each transaction or SMS, not the account's settings. */
const BALANCE_FIELDS = new Set(["balance", "timestamp", "transactionId", "smsSource", "sourceType", "createdAt", "id", "cardBillAsOf"]);
/** Text longer than this isn't copied into the log (notes are at most 2,000 characters). */
const MAX_TEXT = 2000;

const str = (v: unknown) => (typeof v === "string" ? v : "");
const num = (v: unknown) => (typeof v === "number" && Number.isSafeInteger(v) ? v : null);
export const isTrashed = (x: Version | null) => !!x && (x.deleted || x.data?.isDeleted === true);
export const isLive = (x: Version | null) => !!x && !x.deleted && !!x.data && x.data.isDeleted !== true;
export const same = (a: unknown, b: unknown) => JSON.stringify(a ?? null) === JSON.stringify(b ?? null);
/** An account's key: "bank\0last4", as the phone keys every account query. */
export const accountKey = (d: Row | null) => `${str(d?.bankName)}\u0000${str(d?.accountLast4)}`;

/** A value safe to keep: no SMS text, nothing huge. */
export function keep(v: unknown): unknown {
  if (typeof v === "string") return v.length > MAX_TEXT ? null : v;
  if (v && typeof v === "object") return JSON.stringify(v).length > MAX_TEXT ? null : v;
  return v ?? null;
}

/** The fields that differ, before and after, bookkeeping left out. */
export function changedFields(before: Row | null, after: Row | null): Fields {
  const out: Fields = {};
  for (const k of new Set([...Object.keys(before ?? {}), ...Object.keys(after ?? {})])) {
    if (QUIET.has(k) || same(before?.[k], after?.[k])) continue;
    out[k] = [keep(before?.[k]), keep(after?.[k])];
  }
  return out;
}

/** Every differing field, bookkeeping included. */
function changedFieldsAll(before: Row | null, after: Row | null) {
  return [...new Set([...Object.keys(before ?? {}), ...Object.keys(after ?? {})])].filter((k) => !same(before?.[k], after?.[k]));
}

/** What a person calls the row. */
export function labelOf(tbl: string, d: Row | null): string {
  if (!d) return "";
  if (tbl === "transactions" || tbl === "subscriptions") return str(d.merchantName);
  if (tbl === "loans") return str(d.personName) || str(d.note);
  if (tbl === "account_balances") return [str(d.bankName), str(d.accountLast4)].filter(Boolean).join(" ");
  if (tbl === "cards") return [str(d.bankName), str(d.cardLast4) || str(d.lastFourDigits)].filter(Boolean).join(" ");
  if (tbl === "exchange_rates") return `${str(d.fromCurrency)} → ${str(d.toCurrency)}`;
  return str(d.name) || str(d.merchantName) || str(d.title);
}

/** A transaction's own facts for the list: amount with its currency, type, category, date. */
export function txInfo(d: Row | null): Row {
  if (!d) return {};
  return { amount: keep(d.amount), currency: str(d.currency) || "INR", type: str(d.transactionType), category: str(d.category), dateTime: str(d.dateTime),
    // On a loan (a repayment or the money lent): trashing it here would leave the loan wrong, so its add is view only.
    ...(typeof d.loanId === "number" ? { onLoan: true } : {}) };
}

/** What a row's entry keeps besides the changed fields: a transaction's facts, else the row's currency, so its amounts read in it. */
function rowInfo(tbl: string, d: Row | null): Row {
  if (tbl === "transactions") return txInfo(d);
  return d && str(d.currency) ? { currency: str(d.currency) } : {};
}

/** What a loan change was: Settle up (or a repayment that paid it off), a reopen, a repayment's new remainder, or something else. */
export function loanChange(fields: Fields): "settle" | "reopen" | "repayment" | null {
  const status = fields.status;
  if (status && status[1] === "SETTLED" && status[0] !== "SETTLED") return "settle";
  if (status && status[0] === "SETTLED" && status[1] !== "SETTLED") return "reopen";
  const names = Object.keys(fields);
  if (names.length > 0 && names.every((k) => k === "remainingAmount")) return "repayment";
  return null;
}

/** What the log reads from outside the batch ([entryLookups]); empty in a test of the rows alone. */
export interface Lookups {
  /** Accounts the write starts: no balance row of theirs outside it. */
  newAccounts: Set<string>;
  /** Transactions link rows point at but the batch doesn't carry: by phone id, and by hash (trip exclusions). */
  txById: Map<number, { syncId: string; data: Row }>;
  txByHash: Map<string, { syncId: string; data: Row }>;
  /** Names by phone id. */
  tags: Map<number, string>;
  goals: Map<number, { name: string; currency: string }>;
  groups: Map<number, string>;
  trips: Map<number, string>;
  /** Live rows a transaction has after the write: category splits, and people it is split with. */
  splits: Map<number, number>;
  shares: Map<number, number>;
  /** Each account's newest balance row outside the batch. */
  accountBefore: Map<string, Row>;
  /** Accounts with a new MANUAL row in the batch that have an OPENING row (not a card's or loan's) outside it: kept by hand. */
  openings: Set<string>;
  /** Balance rows outside the batch stamped 1 ns before one of the account's moved MANUAL rows (what a wallet SMS writes). */
  smsRows: Map<string, { at: bigint; balance: unknown }[]>;
}
export const noLookups = (): Lookups => ({
  newAccounts: new Set(), txById: new Map(), txByHash: new Map(), tags: new Map(), goals: new Map(), groups: new Map(), trips: new Map(),
  splits: new Map(), shares: new Map(), accountBefore: new Map(), openings: new Set(), smsRows: new Map(),
});

/** The accounts a batch's transactions touch ("bank\0last4"), and the last digits a transfer names (the phone matches those alone). */
export function txAccounts(logged: Logged[]): { keys: Set<string>; last4: Set<string>; sms: boolean } {
  const keys = new Set<string>(), last4 = new Set<string>();
  let sms = false;
  for (const l of logged) {
    if (l.tbl !== "transactions") continue;
    for (const d of [l.before?.data, l.after.data]) {
      if (!d) continue;
      if (str(d.accountNumber)) keys.add(`${str(d.bankName)}\u0000${str(d.accountNumber)}`);
      for (const k of [d.fromAccount, d.toAccount]) if (str(k)) last4.add(str(k));
    }
    if (!l.before && (str(l.after.data?.smsBody) || str(l.after.data?.smsSender))) sms = true;
  }
  return { keys, last4, sms };
}

const OPENING = "OPENING", MANUAL = "MANUAL";
const sourceOf = (l: Logged) => str(l.after.data?.sourceType);
/** A live balance row that is new, or whose balance moved. */
const balanceMoved = (l: Logged) => isLive(l.after) && (!isLive(l.before) || !same(l.before!.data!.balance, l.after.data!.balance));
const sameAmount = (a: unknown, b: unknown) => {
  try { return dec(String(a)).eq(dec(String(b))); } catch { return same(a, b); }
};
/** An OPENING row of an account kept by hand (not a card's or loan's) whose balance moved. */
const openingMoved = (l: Logged) => sourceOf(l) === OPENING && isLive(l.before) && balanceMoved(l) && !isLiability(l.after.data!);

/**
 * Whether an account's balance rows in a batch were set by hand, as the phone's
 * `AccountBalanceRepository` writes them (docs/activity-log-plan.md, "Accounts"):
 *
 * - `setManualCurrentBalance` (Update balance on an account kept by hand): its OPENING row moves, and the MANUAL row with it: yes;
 * - `anchorManualBalanceToSms` (a wallet SMS): the same two move, but the MANUAL row is stamped 1 ns after the
 *   SMS's own balance row on that account (SmsTransactionProcessor writes it first), with the same balance: no;
 * - `setCurrentBalance` on an SMS-tracked account (Update balance): a new MANUAL row, and no OPENING row: yes;
 * - `recomputeManualBalance` / `settleManualBalances` (a transaction, or after a sync): only the MANUAL row moves
 *   (or is first written, on an account that has an OPENING row): no;
 * - `ensureManualOpening` makes a new OPENING row during either kind: the rows can't tell ("unsure").
 */
export function setByHand(key: string, rows: Logged[], lk: Lookups): "yes" | "no" | "unsure" {
  const openings = rows.filter((r) => isLive(r.after) && sourceOf(r) === OPENING);
  if (openings.some((r) => !isLive(r.before))) return "unsure";
  const manuals = rows.filter((r) => sourceOf(r) === MANUAL && balanceMoved(r));
  if (rows.some(openingMoved)) {
    const anchored = (m: Logged) => {
      const t = nanosOf(m.after.data!.timestamp);
      if (t === null) return false;
      const smsAt = t - 1n, balance = m.after.data!.balance;
      const inBatch = rows.some((r) => isLive(r.after) && sourceOf(r) !== MANUAL && sourceOf(r) !== OPENING
        && nanosOf(r.after.data!.timestamp) === smsAt && sameAmount(r.after.data!.balance, balance));
      return inBatch || (lk.smsRows.get(key) ?? []).some((x) => x.at === smsAt && sameAmount(x.balance, balance));
    };
    return manuals.length > 0 && manuals.every(anchored) ? "no" : "yes";
  }
  if (!manuals.some((r) => !isLive(r.before))) return "no";
  const keptByHand = lk.openings.has(key) || openings.some((r) => !isLiability(r.after.data!));
  return keptByHand ? "no" : "yes";
}

/** Merges link facts into an entry's `info.links`. */
function addLink(e: NewEntry, k: string, v: unknown) {
  const links = (e.info.links ??= {}) as Row;
  if (Array.isArray(v)) links[k] = [...((links[k] as unknown[]) ?? []), ...v];
  else links[k] = v;
}

/**
 * The entries one write makes. Rows that only follow give none: counted on the entries they go with
 * (`info.also`: "balance", "moneyBack", "loan"; and `info.followers` for the rows a rename rewrote).
 */
export function entriesOf(logged: Logged[], lk: Lookups = noLookups()): NewEntry[] {
  const out: NewEntry[] = [];
  let followers = 0;
  const renames = logged.some((l) => l.tbl === "categories" && isLive(l.before) && isLive(l.after) && l.before!.data!.name !== l.after.data!.name);
  /** A row a rename rewrote: every change it has is the new name. */
  const renamed = (l: Logged) => renames && l.tbl !== "categories" && isLive(l.before) && isLive(l.after) && changedFieldsAll(l.before!.data, l.after.data).every((k) => RENAME_FIELDS.has(k));
  const idOf = (l: Logged) => num(l.after.data?.id) ?? num(l.before?.data?.id);
  const inBatch = (tbl: string, id: number | null) => id !== null && logged.some((l) => l.tbl === tbl && idOf(l) === id);
  const touched = txAccounts(logged);

  // Loans a transaction in this batch was linked to, or whose linked amount moved: a repayment.
  const repaidLoans = new Set<number>();
  for (const l of logged) {
    const a = l.after.data, b = l.before?.data ?? null;
    if (l.tbl !== "transactions" || !isLive(l.after) || typeof a?.loanId !== "number") continue;
    if (!isLive(l.before) || b?.loanId !== a.loanId || !same(b?.loanContribution, a.loanContribution) || !same(b?.amount, a.amount)) repaidLoans.add(a.loanId);
  }
  // Loans a split share or a bill someone else paid in this batch points at: they follow that entry.
  const linkedLoans = new Set<number>();
  for (const l of logged) {
    if (l.tbl !== "loan_shares" && l.tbl !== "borrowed_bills") continue;
    const id = num((l.after.data ?? l.before?.data)?.loanId);
    if (id !== null) linkedLoans.add(id);
  }

  const txEntries = new Map<string, NewEntry>();
  const also = new Map<NewEntry, Set<string>>();
  const plain = new Map<string, Logged[]>();
  let moneyBack = 0, loanFollowers = 0;
  const balanceFollow = new Set<string>();

  for (const l of logged) {
    const before = l.before, after = l.after;
    const b = before?.data ?? null, a = after.data;
    if (renamed(l)) { followers++; continue; }
    if (AUTOMATIC.has(l.tbl) || l.tbl === "account_balances" || l.tbl in LINKS) continue; // below
    if (l.tbl === "exchange_rates" && b?.isCustomRate !== true && a?.isCustomRate !== true) continue; // fetched, not set
    if (l.tbl in CHILD) {
      const [parent, field] = CHILD[l.tbl]!;
      if (inBatch(parent, num((a ?? b)?.[field]))) followers++;
      else plain.set(l.tbl, [...(plain.get(l.tbl) ?? []), l]);
      continue;
    }
    if (l.tbl === "loans" && linkedLoans.has(idOf(l) ?? -1)) { loanFollowers++; continue; }
    if (!LISTED.has(l.tbl) && l.tbl !== "exchange_rates") {
      // preferences, and any table added later: a plain line when something a person sees changed.
      if (!isLive(before) || !isLive(after) || Object.keys(changedFields(b, a)).length) plain.set(l.tbl, [...(plain.get(l.tbl) ?? []), l]);
      continue;
    }
    const tx = l.tbl === "transactions";
    const wasLive = isLive(before), nowLive = isLive(after);
    let e: NewEntry | null = null;
    if (!wasLive && nowLive) {
      const restored = tx && isTrashed(before);
      const fromSms = tx && !restored && (str(a!.smsBody) !== "" || str(a!.smsSender) !== "");
      e = { kind: "add", action: restored ? "restored" : "added", tbl: l.tbl, syncId: l.syncId, label: labelOf(l.tbl, a), fromSms, info: rowInfo(l.tbl, a) };
    } else if (wasLive && !nowLive) {
      const kept = tx && isTrashed(after) && !!a;
      e = { kind: "delete", action: kept ? "trashed" : "deleted", tbl: l.tbl, syncId: l.syncId, label: labelOf(l.tbl, b), fromSms: false, info: rowInfo(l.tbl, b) };
    } else if (wasLive && nowLive) {
      const fields = changedFields(b, a);
      if (!Object.keys(fields).length) {
        if (tx && changedFieldsAll(b, a).some((k) => k === "refundedTotal" || k === "refundLinkedTotal")) moneyBack++;
        else followers++;
        continue;
      }
      // A settle in the same batch as a repayment on that loan is the repayment's doing (recordRepayment).
      const byRepayment = l.tbl === "loans" && loanChange(fields) === "settle" && typeof a?.id === "number" && repaidLoans.has(a.id);
      e = { kind: "change", action: "changed", tbl: l.tbl, syncId: l.syncId, label: labelOf(l.tbl, a) || labelOf(l.tbl, b), fromSms: false,
        info: { ...rowInfo(l.tbl, a), fields, ...(byRepayment ? { byRepayment } : {}) } };
    } else { followers++; continue; } // a trashed row changed in the trash, or a delete of what was already gone
    out.push(e);
    if (tx) txEntries.set(l.syncId, e);
  }

  // Accounts: one entry per account for what a person set; balance moves of transactions and SMS follow.
  const accounts = new Map<string, Logged[]>();
  for (const l of logged) if (l.tbl === "account_balances") {
    if (renamed(l)) continue;
    const key = accountKey(l.before?.data ?? l.after.data);
    accounts.set(key, [...(accounts.get(key) ?? []), l]);
  }
  for (const [key, rows] of accounts) {
    if (lk.newAccounts.has(key)) {
      const first = rows.find((r) => !r.before && r.after.data) ?? rows[0]!;
      const a = first.after.data!;
      out.push({ kind: "add", action: "added", tbl: "account_balances", syncId: first.syncId, label: labelOf("account_balances", a), fromSms: false, info: { currency: str(a.currency), accountType: str(a.accountType) } });
      followers += rows.length - 1;
      continue;
    }
    const last4 = key.split("\u0000")[1] ?? "";
    // A transaction on this account in the batch, or a new balance row of one (a card's SMS rewrites what is left of its limit).
    const txHere = touched.keys.has(key) || touched.last4.has(last4)
      || rows.some((r) => isLive(r.after) && !isLive(r.before) && sourceOf(r) !== MANUAL && sourceOf(r) !== OPENING);
    const hand = setByHand(key, rows, lk);
    // Where the rows can't tell, the old rule for this account only: no transaction on it, and no SMS, in the batch.
    const byHand = hand === "unsure" ? !(touched.keys.has(key) || touched.last4.has(last4) || touched.sms) : hand === "yes";
    const fields: Fields = {};
    let lead: Logged | null = null;
    const setting = (k: string, b: unknown, a: unknown) => {
      if (BALANCE_FIELDS.has(k) || (k === "accountType" && b == null) || (k === "creditLimit" && txHere) || k in fields) return false;
      fields[k] = [keep(b), keep(a)];
      return true;
    };
    for (const r of rows) {
      if (!isLive(r.after)) continue;
      // A new row says what changed only when it was written by hand ("Update balance" copies the settings).
      const byHand = r.after.data!.sourceType === "MANUAL" || r.after.data!.sourceType === "OPENING";
      const was = isLive(r.before) ? r.before!.data : byHand ? lk.accountBefore.get(key) ?? null : null;
      if (!was) continue;
      for (const [k, [b, a]] of Object.entries(changedFields(was, r.after.data))) if (setting(k, b, a)) lead ??= r;
    }
    if (byHand) {
      // Set by hand: the newest MANUAL row with a new balance ("Update balance"), else a moved OPENING anchor.
      const moved = (r: Logged, source: string) => isLive(r.after) && r.after.data!.sourceType === source && (!isLive(r.before) || !same(r.before!.data!.balance, r.after.data!.balance));
      const pick = (source: string) => rows.filter((r) => moved(r, source)).sort((x, y) => str(y.after.data!.timestamp).localeCompare(str(x.after.data!.timestamp)))[0];
      const manual = pick("MANUAL"), opening = manual ? undefined : pick("OPENING");
      const r = manual ?? opening;
      if (r) {
        const was = isLive(r.before) ? r.before!.data!.balance : manual ? lk.accountBefore.get(key)?.balance : undefined;
        fields[manual ? "balance" : "openingBalance"] = [keep(was ?? null), keep(r.after.data!.balance)];
        lead = r;
      }
    }
    if (lead) {
      const d = lead.after.data!, first = rows[0]!.before?.data ?? d;
      // Told by the old rule: a transaction on the account in the next batch takes the balance off again (sameSync).
      const guessed = hand === "unsure" && ("balance" in fields || "openingBalance" in fields);
      out.push({ kind: "change", action: "changed", tbl: "account_balances", syncId: lead.syncId, label: labelOf("account_balances", d), fromSms: false,
        info: { currency: str(d.currency), fields, account: [str(first.bankName), str(first.accountLast4)], rows: rows.length, ...(guessed ? { guessed } : {}) } });
      followers += rows.length - 1;
    } else {
      balanceFollow.add(key);
      balanceFollow.add(`\u0000${last4}`);
    }
  }

  // Links: one entry on their transaction, whatever else changed with it.
  const txRows = new Map<number, Logged>();
  const txHashes = new Map<string, Logged>();
  for (const l of logged) if (l.tbl === "transactions") {
    const id = idOf(l);
    if (id !== null) txRows.set(id, l);
    const h = str(l.after.data?.transactionHash) || str(l.before?.data?.transactionHash);
    if (h) txHashes.set(h, l);
  }
  const namesIn = (tbl: string) => new Map(logged.filter((l) => l.tbl === tbl && l.after.data).map((l) => [idOf(l), str(l.after.data!.name)]));
  const tagNames = namesIn("tags"), goalNames = namesIn("goals"), groupNames = namesIn("people_groups"), tripNames = namesIn("transaction_groups");
  const liveIn = (tbl: string, txId: number) => logged.filter((l) => l.tbl === tbl && isLive(l.after) && l.after.data!.transactionId === txId).length;
  for (const l of logged) {
    const field = LINKS[l.tbl];
    if (!field || renamed(l)) continue;
    const live = isLive(l.after), was = isLive(l.before);
    const d = (live ? l.after.data : l.before?.data) ?? null;
    if (!d || (!live && !was)) { followers++; continue; }
    const ref = d[field];
    // A goal contribution of no transaction is the goal's: a plain line on it.
    if (l.tbl === "goal_contributions" && ref == null) { plain.set(l.tbl, [...(plain.get(l.tbl) ?? []), l]); continue; }
    const inThis = typeof ref === "number" ? txRows.get(ref) : typeof ref === "string" ? txHashes.get(ref) : undefined;
    let target: { syncId: string; data: Row } | undefined;
    if (inThis) {
      // Added, deleted or trashed with it: part of that entry.
      if (!isLive(inThis.before) || !isLive(inThis.after)) { followers++; continue; }
      target = { syncId: inThis.syncId, data: inThis.after.data! };
    } else target = typeof ref === "number" ? lk.txById.get(ref) : typeof ref === "string" ? lk.txByHash.get(ref) : undefined;
    if (!target) { plain.set(l.tbl, [...(plain.get(l.tbl) ?? []), l]); continue; }
    let e = txEntries.get(target.syncId);
    if (!e) {
      e = { kind: "change", action: "changed", tbl: "transactions", syncId: target.syncId, label: labelOf("transactions", target.data), fromSms: false, info: txInfo(target.data) };
      out.push(e);
      txEntries.set(target.syncId, e);
    }
    const txId = num(target.data.id) ?? -1;
    const id = (k: string) => num(d[k]) ?? -1;
    switch (l.tbl) {
      case "transaction_splits": addLink(e, "splits", lk.splits.get(txId) ?? liveIn(l.tbl, txId)); break;
      case "loan_shares": addLink(e, "people", lk.shares.get(txId) ?? liveIn(l.tbl, txId)); break;
      case "transaction_tag_cross_refs": {
        if (live === was) break;
        const name = lk.tags.get(id("tagId")) ?? tagNames.get(id("tagId")) ?? "a tag";
        addLink(e, live ? "tagsAdded" : "tagsRemoved", [name]);
        break;
      }
      case "refund_links": addLink(e, "moneyBack", [{ amount: keep(d.amount), linked: live }]); break;
      case "goal_contributions": {
        const g = lk.goals.get(id("goalId"));
        addLink(e, "goals", [{ name: g?.name ?? goalNames.get(id("goalId")) ?? "", amount: keep(d.amount), currency: g?.currency ?? "", removed: !live }]);
        break;
      }
      case "people_group_bills": addLink(e, "group", { name: lk.groups.get(id("groupId")) ?? groupNames.get(id("groupId")) ?? "", removed: !live }); break;
      case "borrowed_bills": addLink(e, "paidBy", { amount: keep(d.amount), removed: !live }); break;
      case "trip_exclusions": addLink(e, "trip", { name: lk.trips.get(id("groupId")) ?? tripNames.get(id("groupId")) ?? "", left: live }); break;
    }
  }

  // Plain lines: what a person changed that has no words of its own.
  for (const [tbl, rows] of plain) {
    out.push({ kind: "change", action: "changed", tbl, syncId: rows.length === 1 ? rows[0]!.syncId : null, label: "", fromSms: false, info: { rows: rows.length, plain: true } });
  }

  // What followed, on the entries it goes with.
  const txs = [...txEntries.values()];
  for (const e of txs) {
    const set = new Set<string>();
    const l = logged.find((x) => x.tbl === "transactions" && x.syncId === e.syncId);
    const d = l?.after.data ?? l?.before?.data;
    if (d && (balanceFollow.has(`${str(d.bankName)}\u0000${str(d.accountNumber)}`) || [d.fromAccount, d.toAccount].some((k) => str(k) && balanceFollow.has(`\u0000${str(k)}`)))) set.add("balance");
    if (moneyBack && txs.length === 1 && !(e.info.links as Row | undefined)?.moneyBack) set.add("moneyBack");
    if (loanFollowers && e.info.links) set.add("loan");
    if (set.size) also.set(e, set);
  }
  for (const [e, set] of also) e.info = { ...e.info, also: [...set] };
  if (renames && followers > 0) for (const e of out) if (e.tbl === "categories" && e.info.fields && "name" in (e.info.fields as Row)) e.info = { ...e.info, followers };
  return out;
}

/** The lookups [entriesOf] needs from outside the batch, read only when the batch has such rows. */
export async function entryLookups(tx: Tx, userId: string, logged: Logged[]): Promise<Lookups> {
  const lk = noLookups();
  const r = s.syncRows;
  // Field names are this file's own constants, written into the query so GROUP BY matches it.
  const field = (k: string) => sql<string>`${r.data}->>${sql.raw(`'${k}'`)}`;
  const live = (tbl: string) => and(eq(r.userId, userId), eq(r.tbl, tbl), eq(r.deleted, false));

  // Accounts this write starts, and the newest row of each other account it touches.
  const balanceRows = logged.filter((l) => l.tbl === "account_balances");
  if (balanceRows.length) {
    const ids = balanceRows.map((l) => l.syncId);
    for (const key of new Set(balanceRows.filter((l) => !isLive(l.before) && l.after.data).map((l) => accountKey(l.after.data)))) {
      const [bank, last4] = key.split("\u0000") as [string, string];
      const [prev] = await tx.select({ data: r.data }).from(r)
        .where(and(live("account_balances"), eq(field("bankName"), bank), eq(field("accountLast4"), last4), notInArray(r.syncId, ids)))
        .orderBy(desc(field("timestamp"))).limit(1);
      // An account whose only rows are rewritten in this batch isn't new: what they were stands for before.
      const rewritten = balanceRows.filter((l) => isLive(l.before) && accountKey(l.before!.data) === key)
        .sort((x, y) => str(y.before!.data!.timestamp).localeCompare(str(x.before!.data!.timestamp)))[0];
      if (prev?.data) lk.accountBefore.set(key, prev.data);
      else if (rewritten) lk.accountBefore.set(key, rewritten.before!.data!);
      else lk.newAccounts.add(key);
    }
    // What [setByHand] reads from outside the batch.
    const byAccount = new Map<string, Logged[]>();
    for (const l of balanceRows) {
      const key = accountKey(l.before?.data ?? l.after.data);
      byAccount.set(key, [...(byAccount.get(key) ?? []), l]);
    }
    for (const [key, rows] of byAccount) {
      if (lk.newAccounts.has(key) || rows.some((l) => sourceOf(l) === OPENING && isLive(l.after) && !isLive(l.before))) continue;
      const [bank, last4] = key.split("\u0000") as [string, string];
      const account = and(live("account_balances"), eq(field("bankName"), bank), eq(field("accountLast4"), last4), notInArray(r.syncId, ids));
      if (rows.some(openingMoved)) {
        // A wallet SMS's own balance row, 1 ns before a MANUAL row (looked up by its minute: the phone leaves out zero seconds).
        const wanted = rows.filter((l) => sourceOf(l) === MANUAL && balanceMoved(l)).map((l) => nanosOf(l.after.data!.timestamp))
          .filter((t): t is bigint => t !== null).map((t) => t - 1n);
        for (const minute of new Set(wanted.map((t) => isoLocal(t).slice(0, 16)))) {
          const found = await tx.select({ data: r.data }).from(r)
            .where(and(account, sql`${field("timestamp")} like ${`${minute}%`}`, notInArray(field("sourceType"), [MANUAL, OPENING])));
          for (const x of found) {
            const t = x.data ? nanosOf(x.data.timestamp) : null;
            if (t !== null && wanted.includes(t)) lk.smsRows.set(key, [...(lk.smsRows.get(key) ?? []), { at: t, balance: x.data!.balance }]);
          }
        }
      } else if (rows.some((l) => sourceOf(l) === MANUAL && isLive(l.after) && !isLive(l.before))) {
        // A new MANUAL row alone: on an account kept by hand it is the first recompute, not Update balance.
        const openings = await tx.select({ data: r.data }).from(r).where(and(account, eq(field("sourceType"), OPENING)));
        if (openings.some((x) => x.data && !isLiability(x.data))) lk.openings.add(key);
      }
    }
  }

  // The transactions, tags, goals, groups and trips the batch's link rows name.
  const links = logged.filter((l) => l.tbl in LINKS);
  if (!links.length) return lk;
  const ids = (tbl: string, k: string) => [...new Set(links.filter((l) => l.tbl === tbl).map((l) => (l.after.data ?? l.before?.data)?.[k]).filter((v): v is number => num(v) !== null))].map(String);
  const txIds = [...new Set(Object.entries(LINKS).filter(([t, k]) => k === "transactionId" || t === "refund_links").flatMap(([t, k]) => ids(t, k)))];
  const hashes = [...new Set(links.filter((l) => l.tbl === "trip_exclusions").map((l) => str((l.after.data ?? l.before?.data)?.transactionHash)).filter(Boolean))];
  if (txIds.length) for (const x of await tx.select({ syncId: r.syncId, data: r.data }).from(r).where(and(live("transactions"), inArray(field("id"), txIds)))) {
    if (x.data && num(x.data.id) !== null) lk.txById.set(x.data.id as number, { syncId: x.syncId, data: x.data });
  }
  if (hashes.length) for (const x of await tx.select({ syncId: r.syncId, data: r.data }).from(r).where(and(live("transactions"), inArray(field("transactionHash"), hashes)))) {
    if (x.data) lk.txByHash.set(str(x.data.transactionHash), { syncId: x.syncId, data: x.data });
  }
  const names = async (tbl: string, wanted: string[], into: (id: number, d: Row) => void) => {
    if (!wanted.length) return;
    for (const x of await tx.select({ data: r.data }).from(r).where(and(live(tbl), inArray(field("id"), wanted)))) if (x.data && num(x.data.id) !== null) into(x.data.id as number, x.data);
  };
  await names("tags", ids("transaction_tag_cross_refs", "tagId"), (id, d) => lk.tags.set(id, str(d.name)));
  await names("goals", ids("goal_contributions", "goalId"), (id, d) => lk.goals.set(id, { name: str(d.name), currency: str(d.currency) }));
  await names("people_groups", ids("people_group_bills", "groupId"), (id, d) => lk.groups.set(id, str(d.name)));
  await names("transaction_groups", ids("trip_exclusions", "groupId"), (id, d) => lk.trips.set(id, str(d.name)));
  const count = async (tbl: string, into: Map<number, number>) => {
    const wanted = ids(tbl, "transactionId");
    if (!wanted.length) return;
    for (const w of wanted) into.set(Number(w), 0);
    for (const x of await tx.select({ id: field("transactionId"), n: sql<number>`count(*)`.mapWith(Number) }).from(r)
      .where(and(live(tbl), inArray(field("transactionId"), wanted))).groupBy(field("transactionId"))) into.set(Number(x.id), x.n);
  };
  await count("transaction_splits", lk.splits);
  await count("loan_shares", lk.shares);
  return lk;
}
