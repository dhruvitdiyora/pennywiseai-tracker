import "server-only";
import { randomUUID } from "node:crypto";
import { and, eq, or, sql } from "drizzle-orm";
import { D, type Dec } from "@/core/decimal";
import { resolveAccountCurrency } from "@/core/format";
import * as s from "../db/schema";
import type { Tx } from "../import/store";

/**
 * What adding, trashing and restoring a transaction does to account balances, as the phone's
 * `AccountBalanceRepository` does it (insertTransactionWithBalance, deleteWithBalanceShift,
 * restoreWithBalanceShift and what they call), over the stored rows, for an edit made on the
 * site. The rows it writes go up in the same batch as the transaction, so a phone only applies
 * them: it never shifts a pulled row itself.
 *
 * - An SMS-tracked account (and every card or loan) gets a "TRANSACTION" row off its latest one:
 *   the latest balance plus the signed effect (`BalanceCalculator.signedBalanceEffect`, card
 *   aware), or a transfer leg's (`transferLegEffect`).
 * - A manual account (an OPENING row, or a legacy latest MANUAL row with no SMS history) is
 *   re-derived: its OPENING row is pinned from the rows before the write, then its single MANUAL
 *   row becomes opening + the signed sum of its live transactions in its currency.
 * - An account with no balance row moves nothing, and neither does a transaction in another
 *   currency than its account's (`movesIn`: money in different currencies is never summed).
 *
 * One difference, on purpose: a row stamped "now" is put after the account's newest row. The
 * browser's clock can be behind the phone's, and the newest row is the balance (on both sides,
 * and the phone's index wants one row per account and time).
 */

type Row = Record<string, unknown>;

// ── BigDecimal: a value with its scale, so results print as the phone's toPlainString ──

interface Big { v: Dec; scale: number }
const big = (x: unknown): Big => {
  const t = typeof x === "string" || typeof x === "number" ? String(x) : "0";
  return { v: new D(t), scale: t.split(".")[1]?.length ?? 0 };
};
const ZERO: Big = { v: new D(0), scale: 0 };
const plus = (a: Big, b: Big): Big => ({ v: a.v.plus(b.v), scale: Math.max(a.scale, b.scale) });
const neg = (a: Big): Big => ({ v: a.v.neg(), scale: a.scale });
const minus = (a: Big, b: Big) => plus(a, neg(b));
const plain = (a: Big) => (a.v.isZero() ? new D(0) : a.v).toFixed(a.scale);

// ── LocalDateTime, to the nanosecond ──

const DATE_TIME = /^(\d{4}-\d\d-\d\dT\d\d:\d\d)(?::(\d\d)(?:\.(\d{1,9}))?)?$/;

/** A LocalDateTime as nanoseconds since 1970 (as if UTC), or null when it isn't one. */
export function nanosOf(v: unknown): bigint | null {
  if (typeof v !== "string") return null;
  const m = DATE_TIME.exec(v);
  if (!m) return null;
  const ms = Date.parse(`${m[1]}:${m[2] ?? "00"}Z`);
  if (Number.isNaN(ms)) return null;
  return BigInt(ms) * 1_000_000n + BigInt((m[3] ?? "").padEnd(9, "0"));
}

/** DateTimeFormatter.ISO_LOCAL_DATE_TIME, as the phone's backup writes times: seconds always, fractions without trailing zeros. */
export function isoLocal(n: bigint): string {
  const secs = n / 1_000_000_000n;
  const base = new Date(Number(secs) * 1000).toISOString().slice(0, 19);
  const frac = (n % 1_000_000_000n).toString().padStart(9, "0").replace(/0+$/, "");
  return frac ? `${base}.${frac}` : base;
}

// ── Transactions, as the ledger reads them ──

const isTransfer = (t: Row) => t.transactionType === "TRANSFER";
/** TransferPairs.isPairedTransferLeg. */
const isPairedLeg = (t: Row) => isTransfer(t) && t.transferPairId != null;
const currencyOf = (r: Row) => (typeof r.currency === "string" ? r.currency : "INR");
const str = (v: unknown) => (typeof v === "string" ? v : null);

/** TransferPairs.ledgerType: a paired leg moves its account as the debit or credit it was. */
function ledgerType(t: Row): string {
  if (!isPairedLeg(t)) return String(t.transactionType);
  const isFrom = t.accountNumber === t.fromAccount && (t.fromBankName == null || t.bankName === t.fromBankName);
  const isTo = t.accountNumber === t.toAccount && (t.toBankName == null || t.bankName === t.toBankName);
  return isFrom && !isTo ? "EXPENSE" : isTo && !isFrom ? "INCOME" : "TRANSFER";
}

/** BalanceCalculator.signedBalanceEffect. */
function signedBalanceEffect(isLiability: boolean, type: string, amount: Big): Big {
  switch (type) {
    case "INCOME": return isLiability ? neg(amount) : amount;
    case "EXPENSE": case "CREDIT": case "INVESTMENT": return isLiability ? amount : neg(amount);
    default: return ZERO;
  }
}

/** BalanceCalculator.transferLegEffect. */
function transferLegEffect(isLiability: boolean, incoming: boolean, amount: Big): Big {
  const debit = incoming ? amount : neg(amount);
  return isLiability ? neg(debit) : debit;
}

/** AccountBalanceEntity.isLiability: a card or a loan account, whose balance is owed. */
export const isLiability = (b: Row) => b.isCreditCard === true || (typeof b.accountType === "string" && b.accountType.toLowerCase() === "loan");

interface Balance { syncId: string; data: Row; at: bigint }
type Account = [bank: string, last4: string];

const OPENING = "OPENING";
const MANUAL = "MANUAL";
/** A row stamped "now" goes at least this much after the account's newest row. */
const AFTER = 1_000_000n; // 1 ms

/**
 * One edit's view of the user's account balances and the transactions they're worked out from.
 * Before [written] it reads the transactions as stored; after it, with the edited transaction's
 * new version, as the phone reads its table before and after the write.
 */
export class BalanceBook {
  private readonly balances: Balance[];
  private readonly out = new Map<string, Row>();
  private readonly txCache = new Map<string, Map<string, Row>>();
  private edited: { syncId: string; data: Row } | null = null;

  private constructor(private readonly tx: Tx, private readonly userId: string, private readonly now: bigint, rows: Balance[]) {
    this.balances = rows;
  }

  /** The user's balance rows; [local] is "now" as the phone would stamp it (the browser's local time). */
  static async load(tx: Tx, userId: string, local: string): Promise<BalanceBook> {
    const r = s.syncRows;
    const rows = await tx.select({ syncId: r.syncId, data: r.data }).from(r)
      .where(and(eq(r.userId, userId), eq(r.tbl, "account_balances"), eq(r.deleted, false), sql`${r.data} is not null`));
    const balances = rows.flatMap((x) => {
      const at = nanosOf(x.data!.timestamp);
      return at === null || typeof x.data!.bankName !== "string" || typeof x.data!.accountLast4 !== "string"
        ? [] : [{ syncId: x.syncId, data: x.data!, at }];
    });
    return new BalanceBook(tx, userId, nanosOf(local) ?? BigInt(Date.now()) * 1_000_000n, balances);
  }

  /** The balance rows to write, as upserts (a new row has no phone id). */
  changes(): { tbl: "account_balances"; syncId: string; op: "upsert"; data: Row }[] {
    return [...this.out].map(([syncId, data]) => ({ tbl: "account_balances", syncId, op: "upsert", data }));
  }

  // ── The three edits ──

  /** AddTransactionUseCase → insertTransactionWithBalance: [data] is new, on [account] or none. */
  async added(syncId: string, data: Row, account: Account | null) {
    if (account) await this.ensureManualOpening(...account);
    this.written(syncId, data);
    if (account) await this.applyTransactionToBalance(account, data, null);
  }

  /** DeleteTransactionUseCase → deleteWithBalanceShift: [before] goes to the trash as [after]. */
  async trashed(syncId: string, before: Row, after: Row) {
    await this.pinManualOpenings(before);
    this.written(syncId, after);
    await this.reflect(before, null);
  }

  /** RestoreTransactionUseCase → restoreWithBalanceShift: the trashed [before] is live again as [after]. */
  async restored(syncId: string, before: Row, after: Row) {
    await this.pinManualOpenings(before);
    this.written(syncId, after);
    await this.reflect(null, after);
  }

  /**
   * seedManualAccount (#1805): the OPENING balance of an account added by hand whose live
   * entries are already here (it was deleted and added again). The balance typed is the one
   * after them, so opening = [current] − their signed sum in [currency]; storing [current] as
   * the opening counted them twice at the next change.
   */
  async openingBefore(bank: string, acct: string, currency: string, current: string): Promise<string> {
    return plain(minus(big(current), await this.signedTransactionSum(bank, acct, currency)));
  }

  private written(syncId: string, data: Row) {
    this.edited = { syncId, data };
  }

  /** applyDeleteBalanceShift / applyRestoreBalanceShift. */
  private async reflect(original: Row | null, updated: Row | null) {
    const t = (original ?? updated)!;
    const bank = str(t.bankName), acct = str(t.accountNumber);
    if (bank !== null && acct !== null) await this.ensureManualOpening(bank, acct);
    await this.applyTransactionBalanceShift(original, updated);
    if (bank !== null && acct !== null) await this.recomputeManualBalance(bank, acct);
  }

  // ── AccountBalanceRepository ──

  /** applyTransactionToBalance. */
  private async applyTransactionToBalance([bank, acct]: Account, t: Row, transactionId: number | null) {
    if (await this.isManualAccount(bank, acct)) return this.recomputeManualBalance(bank, acct);
    const latest = this.latest(bank, acct);
    if (!latest || !this.sameCurrency(latest, t)) return;
    const effect = signedBalanceEffect(isLiability(latest.data), String(t.transactionType), big(t.amount));
    if (!effect.v.isZero()) this.delta(latest, effect, transactionId);
  }

  /** applyTransactionBalanceShift for a delete ([updated] null) or a restore ([original] null). */
  private async applyTransactionBalanceShift(original: Row | null, updated: Row | null) {
    const t = (original ?? updated)!;
    const revert = original !== null;
    const transactionId = updated && typeof updated.id === "number" && updated.id > 0 ? updated.id : null;
    if (isTransfer(t) && !isPairedLeg(t)) {
      await this.shiftTransferLeg(str(t.fromAccount), false, revert, t, transactionId, str(t.fromBankName));
      await this.shiftTransferLeg(str(t.toAccount), true, revert, t, transactionId, str(t.toBankName));
      return;
    }
    const named = str(t.bankName), card = str(t.accountNumber);
    if (named === null || card === null) return;
    const [bank, acct] = (await this.linkedDebitAccount(named, card, t)) ?? [named, card];
    // shiftSingleAccount
    if (await this.isManualAccount(bank, acct)) return;
    const latest = this.latest(bank, acct);
    if (!latest || !this.sameCurrency(latest, t)) return;
    let effect = signedBalanceEffect(isLiability(latest.data), ledgerType(t), big(t.amount));
    if (revert) effect = neg(effect);
    if (!effect.v.isZero()) this.delta(latest, effect, transactionId);
  }

  /**
   * ownBalanceRow's debit-card lookup (#1785): a spend on a debit card names the card, but the
   * phone wrote its balance row on the account the card is linked to. That account moves, as on
   * the phone, when it holds this transaction's own row (the SMS reached it); otherwise null.
   */
  private async linkedDebitAccount(bank: string, card: string, t: Row): Promise<Account | null> {
    if (this.account(bank, card).length > 0 || typeof t.id !== "number") return null;
    const r = s.syncRows;
    const cards = await this.tx.select({ data: r.data }).from(r)
      .where(and(eq(r.userId, this.userId), eq(r.tbl, "cards"), eq(r.deleted, false), sql`${r.data} is not null`,
        sql`${r.data}->>'bankName' = ${bank}`, sql`${r.data}->>'cardLast4' = ${card}`, sql`${r.data}->>'cardType' = 'DEBIT'`));
    for (const c of cards) {
      const linked = str(c.data!.accountLast4);
      if (linked !== null && this.account(bank, linked).some((b) => b.data.transactionId === t.id)) return [bank, linked];
    }
    return null;
  }

  /** shiftTransferLeg. */
  private async shiftTransferLeg(last4: string | null, incoming: boolean, revert: boolean, t: Row, transactionId: number | null, bank: string | null) {
    if (last4 === null) return;
    const latest = bank !== null ? this.latest(bank, last4) : this.latestByLast4(last4);
    if (!latest) return;
    const [lb, la] = [latest.data.bankName as string, latest.data.accountLast4 as string];
    if (await this.isManualAccount(lb, la)) {
      await this.ensureManualOpening(lb, la);
      return this.recomputeManualBalance(lb, la);
    }
    if (!this.sameCurrency(latest, t)) return;
    let effect = transferLegEffect(isLiability(latest.data), incoming, big(t.amount));
    if (revert) effect = neg(effect);
    if (!effect.v.isZero()) this.delta(latest, effect, transactionId);
  }

  /** insertBalanceDelta: a copy of the latest row, moved by [delta], stamped now. */
  private delta(latest: Balance, delta: Big, transactionId: number | null) {
    const [bank, acct] = [latest.data.bankName as string, latest.data.accountLast4 as string];
    this.insert(latest.data, {
      balance: plain(plus(big(latest.data.balance), delta)), timestamp: this.stamp(bank, acct),
      transactionId, sourceType: "TRANSACTION", smsSource: null,
    });
  }

  /** isManualAccount: an OPENING row (not a card or loan), or a legacy latest MANUAL row with no SMS history. */
  private async isManualAccount(bank: string, acct: string): Promise<boolean> {
    const opening = this.opening(bank, acct);
    if (opening) return !isLiability(opening.data);
    const latest = this.latest(bank, acct);
    if (!latest || latest.data.sourceType !== MANUAL || isLiability(latest.data)) return false;
    return !this.account(bank, acct).some((b) => b.data.smsSource != null);
  }

  /** pinManualOpenings: every account [t] moves, before the write. */
  private async pinManualOpenings(t: Row) {
    const legs: [string | null, string | null][] = isTransfer(t) && !isPairedLeg(t)
      ? [[str(t.fromBankName), str(t.fromAccount)], [str(t.toBankName), str(t.toAccount)]]
      : [[str(t.bankName), str(t.accountNumber)]];
    const seen = new Set<string>();
    for (const [bank, acct] of legs) {
      if (acct === null) continue;
      const b = bank ?? (this.latestByLast4(acct)?.data.bankName as string | undefined);
      if (b === undefined || seen.has(`${b}\u0000${acct}`)) continue;
      seen.add(`${b}\u0000${acct}`);
      await this.ensureManualOpening(b, acct);
    }
  }

  /** ensureManualOpening: opening = the latest balance − the signed sum, just before the account's first row. */
  private async ensureManualOpening(bank: string, acct: string) {
    if (this.opening(bank, acct)) return;
    if (!(await this.isManualAccount(bank, acct))) return;
    const latest = this.latest(bank, acct);
    if (!latest) return;
    const sum = await this.signedTransactionSum(bank, acct, currencyOf(latest.data));
    const earliest = this.account(bank, acct).reduce((m, b) => (b.at < m ? b.at : m), latest.at);
    this.insert(latest.data, {
      balance: plain(minus(big(latest.data.balance), sum)), timestamp: isoLocal(earliest - 1n),
      transactionId: null, sourceType: OPENING, smsSource: null,
    });
  }

  /** recomputeManualBalance → writeManualCurrentRow: the MANUAL row becomes opening + sum, stamped now. */
  private async recomputeManualBalance(bank: string, acct: string) {
    if (!(await this.isManualAccount(bank, acct))) return;
    await this.ensureManualOpening(bank, acct);
    const opening = this.opening(bank, acct);
    if (!opening) return;
    const current = plain(plus(big(opening.data.balance), await this.signedTransactionSum(bank, acct, currencyOf(opening.data))));
    const timestamp = this.stamp(bank, acct);
    const existing = this.newest(this.account(bank, acct).filter((b) => b.data.sourceType === MANUAL));
    if (existing) this.update(existing, { balance: current, timestamp });
    else this.insert(opening.data, { balance: current, timestamp, sourceType: MANUAL });
  }

  /** signedTransactionSum / ledger.signedAccountSum: the account's live transactions in [currency], signed. */
  private async signedTransactionSum(bank: string, acct: string, currency: string): Promise<Big> {
    const rows = await this.transactions(bank, acct);
    const counts = (t: Row) => currencyOf(t) === currency;
    let sum = ZERO;
    for (const t of rows) {
      if (t.bankName !== bank || t.accountNumber !== acct || isTransfer(t) || !counts(t)) continue;
      sum = t.transactionType === "INCOME" ? plus(sum, big(t.amount)) : minus(sum, big(t.amount));
    }
    for (const t of rows) {
      if (!isTransfer(t) || (t.fromAccount !== acct && t.toAccount !== acct) || !counts(t)) continue;
      if (isPairedLeg(t)) {
        if (t.bankName === bank && t.accountNumber === acct) {
          const type = ledgerType(t);
          if (type === "INCOME") sum = plus(sum, big(t.amount));
          else if (type === "EXPENSE") sum = minus(sum, big(t.amount));
        }
        continue;
      }
      if (t.toAccount === acct && (t.toBankName == null || t.toBankName === bank)) sum = plus(sum, big(t.amount));
      if (t.fromAccount === acct && (t.fromBankName == null || t.fromBankName === bank)) sum = minus(sum, big(t.amount));
    }
    return sum;
  }

  // ── The DAO's reads, over the rows in memory ──

  private account(bank: string, acct: string) {
    return this.balances.filter((b) => b.data.bankName === bank && b.data.accountLast4 === acct);
  }

  /** ORDER BY timestamp DESC LIMIT 1; on a tie the later row (a row with no phone id yet is the newest). */
  private newest(rows: Balance[]): Balance | null {
    const id = (b: Balance) => (typeof b.data.id === "number" && b.data.id > 0 ? b.data.id : Number.MAX_SAFE_INTEGER);
    return rows.reduce<Balance | null>((m, b) => (!m || b.at > m.at || (b.at === m.at && id(b) >= id(m)) ? b : m), null);
  }

  private latest(bank: string, acct: string) { return this.newest(this.account(bank, acct)); }
  private latestByLast4(acct: string) { return this.newest(this.balances.filter((b) => b.data.accountLast4 === acct)); }

  private opening(bank: string, acct: string) {
    return this.account(bank, acct).filter((b) => b.data.sourceType === OPENING)
      .reduce<Balance | null>((m, b) => (!m || b.at < m.at ? b : m), null);
  }

  /** AccountBalanceRepository.movesIn: only a transaction in the account's own currency (as its pages show it) moves it. */
  private sameCurrency(latest: Balance, t: Row) {
    const d = latest.data;
    return resolveAccountCurrency(str(d.sourceType), currencyOf(d), str(d.bankName)) === currencyOf(t);
  }

  /** "Now" for an account: the phone's clock, after the account's newest row. */
  private stamp(bank: string, acct: string): string {
    const newest = this.latest(bank, acct);
    return isoLocal(newest && newest.at + AFTER > this.now ? newest.at + AFTER : this.now);
  }

  private insert(template: Row, fields: Row) {
    const data: Row = { ...template, ...fields };
    delete data.id;
    const syncId = randomUUID();
    this.balances.push({ syncId, data, at: nanosOf(data.timestamp)! });
    this.out.set(syncId, data);
  }

  private update(row: Balance, fields: Row) {
    row.data = { ...row.data, ...fields };
    row.at = nanosOf(row.data.timestamp)!;
    this.out.set(row.syncId, row.data);
  }

  /**
   * getTransactionsForAccountStrict + getTransfersForAccount: the live transactions on the
   * account, and the transfers naming its last 4, with the edited one's new version once written.
   */
  private async transactions(bank: string, acct: string): Promise<Row[]> {
    const key = `${bank}\u0000${acct}`;
    let held = this.txCache.get(key);
    if (!held) {
      const r = s.syncRows;
      const field = (name: string, value: string) => sql`${r.data}->>${name} = ${value}`;
      const rows = await this.tx.select({ syncId: r.syncId, data: r.data }).from(r)
        .where(and(eq(r.userId, this.userId), eq(r.tbl, "transactions"), eq(r.deleted, false), sql`${r.data} is not null`,
          or(and(field("bankName", bank), field("accountNumber", acct)),
            and(field("transactionType", "TRANSFER"), or(field("fromAccount", acct), field("toAccount", acct))))));
      held = new Map(rows.map((x) => [x.syncId, x.data!]));
      this.txCache.set(key, held);
    }
    const all = new Map(held);
    if (this.edited) all.set(this.edited.syncId, this.edited.data);
    return [...all.values()].filter((t) => t.isDeleted !== true);
  }
}
