import "server-only";
import { and, asc, eq, inArray, sql } from "drizzle-orm";
import type { BillTx, BorrowedData, GroupBillData, GroupData, LoanData, MemberData, PeopleData, PersonData, ShareData } from "@/core/people";
import type { Db } from "../db";
import * as s from "../db/schema";
import { type Base, loadBase, snapshot } from "./common";

/**
 * People, loans and split groups for the People and Groups pages, read from the stored sync
 * rows (docs/sync-protocol.md, "Tables"): the pages' own tables keep no names on loans and no
 * groups. A row that doesn't read as the phone writes it is left out.
 */

type Row = Record<string, unknown>;
const TABLES = ["people", "loans", "loan_shares", "borrowed_bills", "people_groups", "people_group_members", "people_group_bills"] as const;

const int = (v: unknown): number | null => (typeof v === "number" && Number.isSafeInteger(v) ? v : null);
const str = (v: unknown): string | null => (typeof v === "string" ? v : null);
const DECIMAL = /^-?\d+(\.\d+)?$/;
const amount = (v: unknown): string | null => {
  const t = typeof v === "number" ? String(v) : v;
  return typeof t === "string" && DECIMAL.test(t) ? t : null;
};

function person(r: Row): PersonData | null {
  const id = int(r.id);
  const name = str(r.name);
  return id != null && name != null ? { id, name, isArchived: r.isArchived === true } : null;
}

function loan(r: Row): LoanData | null {
  const id = int(r.id);
  const original = amount(r.originalAmount);
  const remaining = amount(r.remainingAmount);
  if (id == null || original == null || remaining == null || (r.direction !== "LENT" && r.direction !== "BORROWED")) return null;
  return {
    id, personName: str(r.personName) ?? "", personId: int(r.personId), direction: r.direction,
    originalAmount: original, remainingAmount: remaining, currency: str(r.currency) || "INR",
    status: r.status === "SETTLED" ? "SETTLED" : "ACTIVE", note: str(r.note), createdAt: str(r.createdAt),
    updatedAt: str(r.updatedAt), settledAt: str(r.settledAt),
  };
}

function share(r: Row): ShareData | null {
  const id = int(r.id), transactionId = int(r.transactionId), loanId = int(r.loanId), a = amount(r.amount);
  return id != null && transactionId != null && loanId != null && a != null ? { id, transactionId, loanId, amount: a } : null;
}

function borrowed(r: Row): BorrowedData | null {
  const transactionId = int(r.transactionId), loanId = int(r.loanId), a = amount(r.amount), total = amount(r.billTotal) ?? "0";
  return transactionId != null && loanId != null && a != null ? { transactionId, loanId, amount: a, billTotal: total } : null;
}

function group(r: Row): GroupData | null {
  const id = int(r.id);
  return id != null ? { id, name: str(r.name) ?? "" } : null;
}

function member(r: Row): MemberData | null {
  const groupId = int(r.groupId), personId = int(r.personId);
  return groupId != null && personId != null ? { groupId, personId } : null;
}

function groupBill(r: Row): GroupBillData | null {
  const transactionId = int(r.transactionId), groupId = int(r.groupId);
  return transactionId != null && groupId != null ? { transactionId, groupId } : null;
}

/** First row per key, newest rev first (a key held twice keeps its latest version). */
function rows<T>(raw: Row[], read: (r: Row) => T | null, key: (x: T) => string): T[] {
  const seen = new Set<string>();
  const out: T[] = [];
  for (const r of raw) {
    const x = read(r);
    if (x == null || seen.has(key(x))) continue;
    seen.add(key(x));
    out.push(x);
  }
  return out;
}

export interface PeopleView { base: Base; data: PeopleData }

/** The signed-in user's people data, or null when they have no data on the site. */
export async function peopleData(db: Db, userId: string): Promise<PeopleView | null> {
  const base = await loadBase(db, userId);
  if (!base) return null;
  const r = s.syncRows;
  const [held, snap] = await Promise.all([
    db.select({ tbl: r.tbl, data: r.data }).from(r)
      .where(and(eq(r.userId, userId), inArray(r.tbl, [...TABLES]), eq(r.deleted, false), sql`${r.data} is not null`))
      .orderBy(asc(r.tbl), sql`${r.rev} desc`),
    snapshot(db, base),
  ]);
  const of = (tbl: (typeof TABLES)[number]) => held.filter((x) => x.tbl === tbl).map((x) => x.data as Row);
  const transactions = new Map<number, BillTx>();
  for (const t of snap.transactions) {
    transactions.set(t.sourceId, {
      sourceId: t.sourceId, merchantName: snap.aliasByMerchant.get(t.merchantName) ?? t.merchantName, amount: t.amount,
      currency: t.currency, dateTime: t.at,
    });
  }
  return {
    base,
    data: {
      people: rows(of("people"), person, (p) => String(p.id)),
      loans: rows(of("loans"), loan, (l) => String(l.id)),
      shares: rows(of("loan_shares"), share, (x) => String(x.id)),
      borrowed: rows(of("borrowed_bills"), borrowed, (x) => String(x.transactionId)),
      groups: rows(of("people_groups"), group, (g) => String(g.id)),
      members: rows(of("people_group_members"), member, (m) => `${m.groupId}:${m.personId}`),
      groupBills: rows(of("people_group_bills"), groupBill, (b) => String(b.transactionId)),
      transactions,
    },
  };
}
