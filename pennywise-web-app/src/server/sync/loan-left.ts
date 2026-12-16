import "server-only";
import { and, eq, sql } from "drizzle-orm";
import { dec, plain } from "@/core/decimal";
import { remaining, repaid } from "@/core/loans";
import type { TransactionRow } from "@/core/rows";
import type { Db } from "../db";
import * as s from "../db/schema";
import type { Tx } from "../import/store";

type Row = Record<string, unknown>;

/**
 * What is still owed on [loan] (its row as stored now), as the phone's
 * `LoanRepository.remainingFor` works it out: `LoanMath.remaining(originalAmount,
 * LoanMath.repaid(direction, getLinkedTransactions(id)))`. Linked rows are the live transactions
 * whose `loanId` is the loan's phone id; each counts its loan part (`loanContribution ?: amount`).
 * The direction and principal are the loan's as they are now, so a loan that turned around
 * (`flipDirection`) is worked out the way it runs now; split-bill shares and bills someone else
 * paid count through the stored principal, as on the phone. Loan events belong to EMI plans
 * (`subscriptions`) and never touch a loan row.
 *
 * Null when a row isn't what the phone would have written: no phone id,
 * a direction it doesn't know, or an amount that isn't a number.
 */
export async function remainingFor(db: Db | Tx, userId: string, loan: Row): Promise<string | null> {
  const id = loan.id;
  if (typeof id !== "number" || !Number.isSafeInteger(id) || id <= 0) return null;
  if (loan.direction !== "LENT" && loan.direction !== "BORROWED") return null;
  const r = s.syncRows;
  const rows = await db.select({ data: r.data }).from(r)
    .where(and(eq(r.userId, userId), eq(r.tbl, "transactions"), eq(r.deleted, false), sql`${r.data}->>'loanId' = ${String(id)}`));
  try {
    const linked: TransactionRow[] = [];
    for (const { data: d } of rows) {
      if (!d || d.isDeleted === true || d.loanId !== id) continue;
      if (typeof d.transactionType !== "string") return null;
      const part = d.loanContribution ?? d.amount;
      if (typeof part !== "string" && typeof part !== "number") return null;
      dec(String(part)); // throws when it isn't a number
      linked.push({ ...(d as unknown as TransactionRow), amount: String(d.amount ?? "0"), loanContribution: d.loanContribution == null ? null : String(d.loanContribution), isDeleted: false });
    }
    const original = loan.originalAmount;
    if (typeof original !== "string" && typeof original !== "number") return null;
    return plain(remaining(dec(String(original)), repaid(loan.direction, linked)));
  } catch {
    return null;
  }
}
