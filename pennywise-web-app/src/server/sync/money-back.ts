import "server-only";
import { and, eq, inArray, or, sql } from "drizzle-orm";
import { D, type Dec } from "@/core/decimal";
import * as s from "../db/schema";
import type { Tx } from "../import/store";
import type { WebChange } from "./web";

/**
 * Money back (`refund_links`) after a transaction is trashed or restored on the site, as the
 * phone's `RefundLinkDao` keeps it: a purchase's `refundedTotal` and an incoming row's
 * `refundLinkedTotal` are the sum of their links whose other side is live, null when there are
 * none. They are always worked out again from the links, never added to or taken from.
 */

type Row = Record<string, unknown>;
interface Link { syncId: string; purchaseId: number; refundId: number; amount: string }
interface Held { syncId: string; data: Row; live: boolean }

const idOf = (v: unknown) => (typeof v === "number" && Number.isSafeInteger(v) && v > 0 ? v : null);
const numeric = (v: unknown) => ((typeof v === "string" || typeof v === "number") && /^-?\d+(\.\d+)?$/.test(String(v)) ? String(v) : null);
const currencyOf = (r: Row) => (typeof r.currency === "string" ? r.currency : "INR").toUpperCase();

function linkOf(syncId: string, d: Row | null | undefined): Link | null {
  const purchaseId = idOf(d?.purchaseId), refundId = idOf(d?.refundId), amount = numeric(d?.amount);
  return purchaseId !== null && refundId !== null && amount !== null ? { syncId, purchaseId, refundId, amount } : null;
}

/** Amounts summed as the phone's BigDecimals (the larger scale is kept); null for none. */
export function sumOrNull(amounts: string[]): string | null {
  if (!amounts.length) return null;
  const scale = Math.max(...amounts.map((a) => a.split(".")[1]?.length ?? 0));
  return amounts.reduce<Dec>((sum, a) => sum.plus(new D(a)), new D(0)).toFixed(scale);
}

const sameAmount = (a: string | null, b: unknown) => {
  const held = numeric(b);
  return a === null || held === null ? a === held : new D(a).eq(new D(held));
};

/** A bill's `lentSharesTotal` from its `loan_shares` rows, as `{ lentSharesTotal }`, or nothing when it already agrees. */
export async function splitTotal(tx: Tx, userId: string, data: Row): Promise<Row> {
  const id = idOf(data.id);
  if (id === null) return {}; // made on the site: no share can point at it yet
  const r = s.syncRows;
  const shares = await tx.select({ data: r.data }).from(r)
    .where(and(eq(r.userId, userId), eq(r.tbl, "loan_shares"), eq(r.deleted, false), sql`${r.data}->>'transactionId' = ${String(id)}`));
  const total = sumOrNull(shares.flatMap((x) => numeric(x.data?.amount) ?? []));
  return sameAmount(total, data.lentSharesTotal) ? {} : { lentSharesTotal: total };
}

/**
 * [changes] with the money back they move: what `syncWithCounterparts` writes for each
 * transaction among them, and for one that is live, `dropBrokenLinks` first (a link that its two
 * rows can't hold any more goes). A link among them (a conflict's version) re-derives both its
 * ends. The other sides are added as their own upserts, stamped [local]; nothing is added for a
 * total that already agrees, nor for another side in the trash, which is worked out again when
 * it is restored.
 */
export async function withMoneyBack(tx: Tx, userId: string, changes: WebChange[], local: string): Promise<WebChange[]> {
  const r = s.syncRows;
  const links = new Map<string, Link>();
  for (const row of await tx.select({ syncId: r.syncId, data: r.data }).from(r)
    .where(and(eq(r.userId, userId), eq(r.tbl, "refund_links"), eq(r.deleted, false)))) {
    const link = linkOf(row.syncId, row.data);
    if (link) links.set(link.syncId, link);
  }
  const affected = new Set<number>(); // transactions whose totals are worked out again
  const check = new Set<string>(); // links that have to fit their two rows
  for (const c of changes.filter((x) => x.tbl === "refund_links")) {
    const before = links.get(c.syncId), after = c.op === "upsert" ? linkOf(c.syncId, c.data) : null;
    for (const l of [before, after]) if (l) affected.add(l.purchaseId).add(l.refundId);
    links.delete(c.syncId);
    if (after) { links.set(c.syncId, after); check.add(c.syncId); }
  }
  const edits = new Map(changes.filter((c) => c.tbl === "transactions").map((c) => [c.syncId, c]));
  if (!links.size && !affected.size) return changes;

  // Every linked row, so each link's other side is known to be live or not.
  const ids = new Set([...affected, ...[...links.values()].flatMap((l) => [l.purchaseId, l.refundId])]);
  const stored = await tx.select({ syncId: r.syncId, data: r.data, deleted: r.deleted }).from(r)
    .where(and(eq(r.userId, userId), eq(r.tbl, "transactions"), sql`${r.data} is not null`,
      or(inArray(sql`${r.data}->>'id'`, [...ids].map(String)), edits.size ? inArray(r.syncId, [...edits.keys()]) : undefined)))
    .orderBy(r.rev);
  const rows = new Map<number, Held>();
  const put = (held: Held) => {
    const id = idOf(held.data.id);
    if (id !== null && (held.live || !rows.get(id)?.live)) rows.set(id, held);
  };
  for (const x of stored) if (!edits.has(x.syncId)) put({ syncId: x.syncId, data: x.data!, live: !x.deleted && x.data!.isDeleted !== true });
  for (const c of edits.values()) {
    const data = c.data ?? stored.find((x) => x.syncId === c.syncId)?.data;
    if (!data) continue;
    const held = { syncId: c.syncId, data, live: c.op === "upsert" && data.isDeleted !== true };
    put(held);
    const id = idOf(data.id);
    if (id === null || rows.get(id) !== held) continue;
    affected.add(id);
    for (const l of links.values()) {
      if (l.purchaseId !== id && l.refundId !== id) continue;
      affected.add(l.purchaseId).add(l.refundId);
      if (held.live) check.add(l.syncId);
    }
  }

  const live = (id: number) => rows.get(id)?.live === true;
  /** getLiveAmountsAsPurchase / getLiveAmountsAsRefund: whatever [id]'s own state, its links to live rows. */
  const asPurchase = (id: number) => sumOrNull([...links.values()].filter((l) => l.purchaseId === id && live(l.refundId)).map((l) => l.amount));
  const asRefund = (id: number) => sumOrNull([...links.values()].filter((l) => l.refundId === id && live(l.purchaseId)).map((l) => l.amount));

  const dropped: WebChange[] = [];
  if (check.size) {
    const goals = new Set((await tx.select({ id: sql<string>`${r.data}->>'transactionId'` }).from(r)
      .where(and(eq(r.userId, userId), eq(r.tbl, "goal_contributions"), eq(r.deleted, false)))).map((g) => g.id));
    const fits = (total: string | null, d: Row) => new D(total ?? "0").lte(new D(numeric(d.amount) ?? "0"));
    // MoneyBack.holdsAsPurchase / holdsAsRefund, and dropBrokenLinks' own conditions.
    const holdsAsPurchase = (id: number, d: Row) => d.loanId == null && d.lentSharesTotal == null && !goals.has(String(id))
      && (d.transactionType === "EXPENSE" || d.transactionType === "CREDIT") && fits(asPurchase(id), d);
    const holdsAsRefund = (id: number, d: Row) => d.loanId == null && d.transferPairId == null && !goals.has(String(id))
      && d.transactionType === "INCOME" && d.budgetImpactType == null && fits(asRefund(id), d);
    // All are judged before any goes, as on the phone. A row the site doesn't hold can't be judged.
    const broken = [...check].map((id) => links.get(id)!).filter((l) => {
      const purchase = rows.get(l.purchaseId)?.data, refund = rows.get(l.refundId)?.data;
      return purchase && refund && (currencyOf(purchase) !== currencyOf(refund)
        || !holdsAsPurchase(l.purchaseId, purchase) || !holdsAsRefund(l.refundId, refund));
    });
    for (const l of broken) {
      links.delete(l.syncId);
      dropped.push({ tbl: "refund_links", syncId: l.syncId, op: "delete" });
    }
  }

  // syncRefundTotals for each affected row.
  const out = new Map<string, WebChange>();
  for (const id of affected) {
    const row = rows.get(id);
    if (!row) continue;
    const edit = edits.get(row.syncId);
    if (!row.live && !edit?.data) continue;
    const refunded = row.live ? asPurchase(id) : null, linked = row.live ? asRefund(id) : null;
    const fields: Row = {
      ...(sameAmount(refunded, row.data.refundedTotal) ? {} : { refundedTotal: refunded }),
      ...(sameAmount(linked, row.data.refundLinkedTotal) ? {} : { refundLinkedTotal: linked }),
    };
    if (!Object.keys(fields).length) continue;
    out.set(row.syncId, edit ? { ...edit, data: { ...row.data, ...fields } }
      : { tbl: "transactions", syncId: row.syncId, op: "upsert", data: { ...row.data, ...fields, updatedAt: local } });
  }
  const gone = new Set(dropped.map((c) => c.syncId));
  return [
    ...changes.filter((c) => !gone.has(c.syncId)).map((c) => out.get(c.syncId) ?? c),
    ...[...out.values()].filter((c) => !edits.has(c.syncId)),
    ...dropped,
  ];
}
