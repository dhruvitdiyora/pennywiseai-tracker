import { describe, expect, it } from "vitest";
import { manualBalanceHistory, netWorthHistory, signedMove } from "./networth";
import type { BalanceRow, TransactionRow } from "./rows";

/** The app's ManualBalanceHistoryTest, plus the sum of ManualBalanceSum.kt. Made-up figures. */
const today = "2026-06-30";
const day = (back: number) => new Date(Date.UTC(2026, 5, 30 - back)).toISOString().slice(0, 10);

const bal = (over: Partial<BalanceRow>): BalanceRow => ({
  sourceId: 1, bankName: "Savings pot", accountLast4: "S001", balance: "0", timestamp: `${day(20)}T09:00:00`, isCreditCard: false, sourceType: "MANUAL",
  accountType: "SAVINGS", currency: "INR", profileId: 1, includeInNetWorth: true, isHidden: false, isArchived: false, ...over,
});
const tx = (over: Partial<TransactionRow>): TransactionRow => ({
  sourceId: 1, amount: "0", currency: "INR", merchantName: "Synthetic", category: "Others", transactionType: "INCOME", dateTime: `${day(90)}T00:00:00`,
  bankName: "Savings pot", accountNumber: "S001", isRecurring: false, isDeleted: false, excludedFromAnalytics: false, fromAccount: null, toAccount: null,
  fromBankName: null, toBankName: null, loanId: null, loanContribution: null, lentSharesTotal: null, budgetCategory: null, budgetImpactType: null,
  profileId: 1, transferPairId: null, ...over,
});
/** Opening 300, then 700 earned long before it was recorded: 1000 on the day it was written down. */
const opening = bal({ sourceId: 2, balance: "300", timestamp: `${day(20)}T08:59:59.999999999`, sourceType: "OPENING" });
const now = (balance: string) => bal({ balance, timestamp: `${today}T10:00:00` });
const old = tx({ amount: "700" });

function shown(balances: BalanceRow[], transactions: TransactionRow[]) {
  const [series] = netWorthHistory({ balances, transactions, ignored: [], profileId: null, countLentBorrowed: false, loans: [] }, "ALL", today, true);
  return (d: string) => series!.points.find((p) => p.date === d)?.net.toFixed();
}

describe("the past of an account kept by hand", () => {
  it("keeps its days as they were when a transaction is added", () => {
    const on = shown([opening, now("1050")], [old, tx({ amount: "50", dateTime: `${day(5)}T00:00:00` })]);
    expect([on(day(20)), on(day(6)), on(day(5)), on(today)]).toEqual(["1000", "1000", "1050", "1050"]);
  });

  it("carries the balance of the day before into a window that starts later", () => {
    const start = `${day(4)}T00:00:00.000000`;
    const rows = [opening, now("1030")];
    const history = manualBalanceHistory(rows, rows, [old, tx({ amount: "50", dateTime: `${day(8)}T00:00:00` }), tx({ amount: "20", transactionType: "EXPENSE", dateTime: `${day(2)}T00:00:00` })], start);
    expect(history.map((r) => r.balance)).toEqual(["1050", "1030", "1030"]);
    expect(history.filter((r) => r.timestamp < start)).toHaveLength(1);
  });

  it("leaves out other currencies, deleted rows and the future, and ends on the stored figure", () => {
    const on = shown([opening, now("990")], [
      old, tx({ amount: "5", currency: "USD", dateTime: `${day(5)}T00:00:00` }), tx({ amount: "9", isDeleted: true, dateTime: `${day(5)}T00:00:00` }),
      tx({ amount: "10", transactionType: "EXPENSE", dateTime: `${day(-3)}T00:00:00` }),
    ]);
    expect([on(day(4)), on(today)]).toEqual(["1000", "990"]);
  });

  it("leaves an account without an opening row as stored", () => {
    const stored = [bal({ balance: "80" }), bal({ sourceId: 3, balance: "65", timestamp: `${day(3)}T12:00:00` })];
    expect(manualBalanceHistory(stored, stored, [tx({ amount: "50", dateTime: `${day(5)}T00:00:00` })], `${day(60)}T00:00:00.000000`)).toEqual(stored);
  });
});

it("signs a transaction as the account sees it", () => {
  const move = (over: Partial<TransactionRow>) => signedMove(tx({ amount: "10", ...over }), opening).toFixed();
  expect(move({})).toBe("10");
  expect(move({ transactionType: "INVESTMENT" })).toBe("-10");
  expect(move({ bankName: "Other" })).toBe("0");
  const transfer = { transactionType: "TRANSFER", bankName: "Other", accountNumber: "9", fromAccount: "9", toAccount: "S001" };
  expect(move(transfer)).toBe("10");
  expect(move({ ...transfer, toBankName: "Another" })).toBe("0");
  expect(move({ ...transfer, fromAccount: "S001", toAccount: "9" })).toBe("-10");
  // A linked pair: each account is moved by its own row only.
  expect(move({ ...transfer, transferPairId: "p" })).toBe("0");
  expect(move({ ...transfer, transferPairId: "p", bankName: "Savings pot", accountNumber: "S001" })).toBe("10");
});
