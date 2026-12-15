import { describe, expect, it } from "vitest";
import { type Dec, dec } from "./decimal";
import { midpoint, periodChangePercent, periodNetSpend, previousPeriods, spendForecast, usualSpend } from "./periods";
import type { TransactionRow, WithSplits } from "./rows";

/** The cases of the app's SpendOutlookTest, CycleAveragesTest and PeriodBarAmountsTest. */
const OCTOBER = ["2026-10-01", "2026-10-31"] as const;
const d = (...v: (string | null)[]) => v.map((x) => (x == null ? null : dec(x)));
const text = (v: Dec | null | undefined) => v?.toFixed() ?? null;

describe("the forecast", () => {
  it("waits a week, then is the pace times the period", () => {
    expect(spendForecast(dec("6000"), OCTOBER, "2026-10-06", [])).toBeNull();
    const f = spendForecast(dec("7000"), OCTOBER, "2026-10-07", [])!;
    expect([text(f.projected), f.daysLeft, f.usual]).toEqual(["31000", 24, null]);
    expect(spendForecast(dec("7000"), OCTOBER, "2026-11-01", [])).toBeNull();
  });

  it("has a usual only with three periods of history", () => {
    expect(usualSpend([])).toBeNull();
    expect(usualSpend(d("1", "2"))).toBeNull();
    expect(usualSpend(d("1", null, "2"))).toBeNull();
    expect(text(usualSpend(d("1", "2", "3", null)))).toBe("2");
    expect(text(usualSpend(d("10000", "10001", "10001.50")))).toBe("10001");
    expect(text(usualSpend(d("1", "2", "2")))).toBe("2");
  });

  it("says how far over the usual it is, and the daily spend that lands on it", () => {
    const f = spendForecast(dec("22000"), OCTOBER, "2026-10-22", d("27000", "30000", "33000"))!;
    expect([f.projected, f.usual, f.overUsual, f.dailyToStayAtUsual].map(text)).toEqual(["31000", "30000", "1000", "888"]);
    const under = spendForecast(dec("10000"), OCTOBER, "2026-10-10", d("40000", "40000", "40000"))!;
    expect([under.overUsual, under.dailyToStayAtUsual]).toEqual([null, null]);
    const past = spendForecast(dec("35000"), OCTOBER, "2026-10-20", d("30000", "30000", "30000"))!;
    expect([past.overUsual, past.dailyToStayAtUsual].map(text)).toEqual(["24250", null]);
  });
});

describe("the periods before", () => {
  it("are five cycles on the same start day, or five financial years", () => {
    expect(previousPeriods("CYCLE", ["2026-11-15", "2026-12-14"], 15).map((p) => p.join(".."))).toEqual([
      "2026-10-15..2026-11-14", "2026-09-15..2026-10-14", "2026-08-15..2026-09-14", "2026-07-15..2026-08-14", "2026-06-15..2026-07-14",
    ]);
    expect(previousPeriods("FINANCIAL_YEAR", ["2026-04-01", "2026-11-20"], 15).slice(0, 2).map((p) => p.join(".."))).toEqual([
      "2025-04-01..2026-03-31", "2024-04-01..2025-03-31",
    ]);
    expect(midpoint({ start: "2026-10-25", end: "2026-11-24" }).slice(0, 7)).toBe("2026-11");
  });

  it("compares in whole per cent, rounded half up, and not with nothing", () => {
    expect(text(periodChangePercent(dec("25000"), dec("0.001")))).toBe("2499999900");
    expect(text(periodChangePercent(dec("88"), dec("100")))).toBe("12");
    expect(text(periodChangePercent(dec("100.5"), dec("100")))).toBe("1");
    expect(periodChangePercent(dec("10"), dec("0"))).toBeNull();
  });

  const row = (category: string, transactionType: string, refund = false): WithSplits => ({
    transaction: {
      sourceId: 1, amount: "10", currency: "JOD", merchantName: "Demo Store", category, transactionType, dateTime: "2026-10-01T09:00:00",
      bankName: null, accountNumber: null, isRecurring: false, isDeleted: false, excludedFromAnalytics: false, fromAccount: null, toAccount: null,
      fromBankName: null, toBankName: null, loanId: null, loanContribution: null, lentSharesTotal: null, budgetCategory: refund ? category : null,
      budgetImpactType: refund ? "DEDUCT_SPENT" : null, profileId: null, transferPairId: null,
    } satisfies TransactionRow,
    splits: [],
  });
  const net = async (rows: WithSplits[], categories: string[] | null) => {
    const r = await periodNetSpend(rows, "EXPENSE", categories && new Set(categories), new Map(), (tx) => dec(tx.amount));
    return [text(r.total), r.hasVisibleRows];
  };
  it("have data only when a row counts in the view", async () => {
    expect(await net([row("Transport", "EXPENSE"), row("Food", "INCOME")], ["Food"])).toEqual(["0", false]);
    expect(await net([row("Food", "EXPENSE"), row("Food", "INCOME", true)], ["Food"])).toEqual(["0", true]);
    expect(await net([row("Food", "INCOME", true)], null)).toEqual(["0", false]);
  });
});
