import { describe, expect, it } from "vitest";
import type { Dec } from "./decimal";
import { type LoanData, type PeopleData, groupDetail, groupNet, groupsList, openOfShare, peopleList, personDetail, personKey, sides, splitOf, summarize } from "./people";

// Made-up people and amounts only.
const loan = (over: Partial<LoanData> & { id: number }): LoanData => ({
  personName: "Alex Example", personId: 1, direction: "LENT", originalAmount: "30", remainingAmount: "30", currency: "EUR",
  status: "ACTIVE", note: null, createdAt: "2026-12-01T09:00:00", updatedAt: "2026-12-01T09:00:00", settledAt: null, ...over,
});
const plain = (m: Map<string, Dec>) => Object.fromEntries([...m].map(([c, v]) => [c, v.toFixed()]));
const bill = (sourceId: number, amount: string, currency: string, dateTime: string) => ({ sourceId, merchantName: `Shop ${sourceId}`, amount, currency, dateTime });

const data: PeopleData = {
  people: [{ id: 1, name: "Alex Example", isArchived: false }, { id: 2, name: "Sam Example", isArchived: false }, { id: 3, name: "Kim Example", isArchived: false }],
  loans: [
    loan({ id: 1, remainingAmount: "30" }), // Alex owes 30 EUR (a split share)
    loan({ id: 2, direction: "BORROWED", remainingAmount: "20", originalAmount: "20" }), // you owe Alex 20 EUR (Alex paid a bill)
    loan({ id: 3, currency: "INR", remainingAmount: "500", originalAmount: "500" }), // Alex owes ₹500
    loan({ id: 4, status: "SETTLED", remainingAmount: "0", settledAt: "2026-12-05T10:00:00" }),
    loan({ id: 5, personId: 2, personName: "Sam Example", direction: "BORROWED", remainingAmount: "15", updatedAt: "2026-12-06T10:00:00" }),
    loan({ id: 6, personId: null, personName: "Old Friend", remainingAmount: "0", status: "SETTLED", updatedAt: "2026-11-01T10:00:00" }),
  ],
  shares: [{ id: 1, transactionId: 10, loanId: 1, amount: "30" }, { id: 2, transactionId: 10, loanId: 7, amount: "30" }, { id: 3, transactionId: 99, loanId: 1, amount: "5" }],
  borrowed: [{ transactionId: 11, loanId: 2, amount: "20", billTotal: "40" }],
  groups: [{ id: 1, name: "flat" }, { id: 2, name: "Trip" }],
  members: [{ groupId: 1, personId: 1 }, { groupId: 1, personId: 2 }, { groupId: 2, personId: 3 }],
  groupBills: [{ transactionId: 10, groupId: 1 }, { transactionId: 11, groupId: 1 }],
  transactions: new Map([[10, bill(10, "90", "EUR", "2026-12-03T20:00:00.000000")], [11, bill(11, "20", "EUR", "2026-12-04T20:00:00.000000")]]),
};

describe("people", () => {
  it("sums open loans per currency and never across currencies", () => {
    const s = summarize(data.loans.filter((l) => l.personId === 1));
    expect(plain(s.owesYou)).toEqual({ EUR: "30", INR: "500" });
    expect(plain(s.youOwe)).toEqual({ EUR: "20" });
    expect(plain(s.net)).toEqual({ EUR: "10", INR: "500" });
    expect(s.open).toBe(3);
    // A currency that nets to zero is dropped, as on the phone.
    expect(plain(summarize([loan({ id: 1 }), loan({ id: 2, direction: "BORROWED" })]).net)).toEqual({});
  });

  it("lists people with open loans first, most recently touched first; group members with no loans last", () => {
    const list = peopleList(data);
    expect(list.map((p) => p.name)).toEqual(["Sam Example", "Alex Example", "Old Friend", "Kim Example"]);
    expect(list.map((p) => p.key)).toEqual(["2", "1", "~Old Friend", "3"]);
    expect(list[1]!.loans.map((l) => l.id)).toEqual([3, 2, 1, 4]); // open first, then settled
    expect(list[2]).toMatchObject({ open: 0, hasSettled: true });
    expect(personKey(null, "Old Friend")).toBe("~Old Friend");
  });

  it("a person's page: their shares of live bills, the bills they paid for you, and their groups", () => {
    const alex = personDetail(data, "1")!;
    expect(alex.shares.map((x) => [x.bill.sourceId, x.amount, x.groupId])).toEqual([[10, "30", 1]]); // bill 99 isn't live
    expect(alex.paidForYou.map((x) => [x.bill.sourceId, x.amount, x.billTotal])).toEqual([[11, "20", "40"]]);
    expect(alex.groups.map((g) => g.name)).toEqual(["flat"]);
    expect(personDetail(data, "9")).toBeNull();
  });

  it("groups: members' balances, the net per currency, and the bills newest first", () => {
    const [flat, trip] = groupsList(data);
    expect(flat!.members.map((m) => [m.name, plain(m.owesYou), plain(m.youOwe)])).toEqual([
      ["Alex Example", { EUR: "30", INR: "500" }, { EUR: "20" }],
      ["Sam Example", {}, { EUR: "15" }],
    ]);
    expect(plain(flat!.net)).toEqual({ EUR: "-5", INR: "500" });
    expect(plain(sides(flat!.net).owesYou)).toEqual({ INR: "500" });
    expect(plain(sides(flat!.net).youOwe)).toEqual({ EUR: "5" });
    expect(plain(trip!.net)).toEqual({});
    const detail = groupDetail(data, 1)!;
    // One bill's shares are added (one currency); the bill Alex paid is what you owe.
    expect(detail.bills.map((b) => [b.bill.sourceId, b.amount.toFixed(), b.lent])).toEqual([[11, "20", false], [10, "60", true]]);
    expect(groupDetail(data, 7)).toBeNull();
    expect(plain(groupNet([]))).toEqual({});
  });

  it("a group's bill: what is left of it from its open loans, then nothing once they are settled", () => {
    // Bill 10: Alex's 30 on open loan 1 (30 left) and a share whose loan is gone (counts as nothing open).
    // Bill 11: Alex paid it, you owe 20 on open loan 2.
    expect(groupDetail(data, 1)!.bills.map((b) => [b.bill.sourceId, b.amount.toFixed(), b.left.toFixed()])).toEqual([[11, "20", "20"], [10, "60", "30"]]);
    const settled = { ...data, loans: data.loans.map((l) => (l.id === 1 || l.id === 2 ? { ...l, status: "SETTLED" as const, remainingAmount: "0" } : l)) };
    expect(groupDetail(settled, 1)!.bills.map((b) => b.left.toFixed())).toEqual(["0", "0"]);
    // A loan holding only this share: exactly what is left of it after a repayment.
    expect(openOfShare("30", loan({ id: 9, remainingAmount: "12.50" })).toFixed()).toBe("12.5");
    // A loan holding more than this bill: the share in full, but never more than the loan has left.
    expect(openOfShare("30", loan({ id: 9, originalAmount: "80", remainingAmount: "60" })).toFixed()).toBe("30");
    expect(openOfShare("30", loan({ id: 9, status: "SETTLED", remainingAmount: "0" })).toFixed()).toBe("0");
    expect(openOfShare("30", undefined).toFixed()).toBe("0");
  });

  it("a transaction's split: who shares it, who paid it, and its group", () => {
    expect(splitOf(data, 10)).toEqual({ shares: [{ key: "1", name: "Alex Example", amount: "30", settled: false }], paidBy: null, group: { id: 1, name: "flat" } });
    expect(splitOf(data, 11)).toMatchObject({ shares: [], paidBy: { key: "1", amount: "20", billTotal: "40" } });
    expect(splitOf(data, 12)).toBeNull();
  });
});
