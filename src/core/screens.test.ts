import { describe, expect, it } from "vitest";
import { spendingTrend } from "./analytics";
import { dec } from "./decimal";
import { homeFigures, monthlyChangePercent } from "./home";
import { rateConverter } from "./rates";
import type { TransactionRow } from "./rows";

let next = 1;
const tx = (over: Partial<TransactionRow & { description: string | null; reference: string | null }>) => ({
  sourceId: next++, amount: "100", currency: "INR", merchantName: "Shop", category: "Food", transactionType: "EXPENSE",
  dateTime: "2026-11-01T10:00:00", bankName: null, accountNumber: null, isRecurring: false, isDeleted: false,
  excludedFromAnalytics: false, fromAccount: null, toAccount: null, fromBankName: null, toBankName: null, loanId: null,
  loanContribution: null, lentSharesTotal: null, budgetCategory: null, budgetImpactType: null, profileId: null, transferPairId: null,
  description: null, reference: null, ...over,
});

describe("spending trend", () => {
  const rows = [
    tx({ amount: "100", dateTime: "2026-11-02T09:00:00" }),
    tx({ amount: "50", dateTime: "2026-11-02T20:00:00" }),
    tx({ amount: "30", dateTime: "2026-12-01T09:00:00" }),
  ];

  it("buckets by day, less that day's refunds, floored at zero, never past today", async () => {
    const trend = await spendingTrend({
      rows, refundsByDay: new Map([["2026-11-03", dec("20")], ["2026-11-02", dec("40")]]), start: "2026-11-01", end: "2026-11-30",
      today: "2026-11-04", bucket: "DAY", amountOf: (t) => dec(t.amount),
    });
    expect(trend.map((p) => `${p.date}=${p.amount.toFixed()}`)).toEqual(["2026-11-01=0", "2026-11-02=110", "2026-11-03=0", "2026-11-04=0"]);
  });

  it("buckets by month and leaves out rows with no rate", async () => {
    const trend = await spendingTrend({
      rows, refundsByDay: new Map(), start: "2026-10-15", end: "2026-12-31", today: "2026-12-31", bucket: "MONTH",
      amountOf: (t) => (t.amount === "50" ? null : dec(t.amount)),
    });
    expect(trend.map((p) => `${p.date}=${p.amount.toFixed()}`)).toEqual(["2026-10-01=0", "2026-11-01=100", "2026-12-01=30"]);
  });
});

describe("home figures", () => {
  const b = (income: string, expenses: string) => ({ income: dec(income), expenses: dec(expenses), total: dec(income).minus(dec(expenses)) });
  const current = { breakdown: new Map([["INR", b("1000", "400")], ["USD", b("0", "10")], ["EUR", b("0", "5")]]), forgiven: new Map([["INR", dec("100")]]) };
  const previous = { samePoint: new Map([["INR", b("0", "250")]]) };
  const convert = rateConverter([{ sourceId: 1, fromCurrency: "USD", toCurrency: "INR", rate: "80", updatedAt: "2026-11-01T00:00:00" }]);

  it("gives one currency's own figures, forgiven loans in spent", async () => {
    const f = await homeFigures(current, previous, "INR", false, convert);
    expect([f.income, f.spent, f.net, f.lastSamePoint, f.change].map((d) => d.toFixed())).toEqual(["1000", "500", "500", "250", "250"]);
    expect(f.changePercent).toBe(100);
    expect(f.leftOut).toEqual([]);
    expect((await homeFigures(current, previous, "JPY", false, convert)).spent.toFixed()).toBe("0");
  });

  it("converts every currency in unified mode and names the ones with no rate", async () => {
    const f = await homeFigures(current, previous, "INR", true, convert);
    expect([f.income, f.spent, f.net].map((d) => d.toFixed())).toEqual(["1000", "1300", "-300"]);
    expect(f.leftOut).toEqual(["EUR"]);
  });

  it("rounds the change half up and has none against zero", () => {
    expect(monthlyChangePercent(dec("1"), dec("3"))).toBe(-67);
    expect(monthlyChangePercent(dec("5"), dec("0"))).toBeNull();
  });
});
