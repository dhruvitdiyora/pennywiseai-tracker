/** Edges the golden backup doesn't reach. The figures follow the Kotlin these files port. */
import { describe, expect, it } from "vitest";
import { analyticsSummary } from "./analytics";
import { formatCurrency, resolveAccountCurrency } from "./format";
import { daysBetween, dayOfWeek, localDateTime, ofEpochDay, plusDays, toEpochDay } from "./dates";
import { dec, divideToScale, setScale } from "./decimal";
import { allForTotals, breakdownByCurrency, countedAmount, countingTransferPairsOnce, forTotals, withSplitsForTotals } from "./ledger";
import { addMoney, sumByCurrency } from "./money";
import { netWorthTotals, trendPoints } from "./networth";
import { convertedEstimate, rateConverter } from "./rates";
import type { BalanceRow, TransactionRow } from "./rows";
import { between, isIgnored, withLinkedCards } from "./scope";

const tx = (over: Partial<TransactionRow>): TransactionRow => ({
  sourceId: 1, amount: "0", currency: "INR", merchantName: "M", category: "Others", transactionType: "EXPENSE",
  dateTime: "2026-11-01T10:00:00", bankName: null, accountNumber: null, isRecurring: false, isDeleted: false,
  excludedFromAnalytics: false, fromAccount: null, toAccount: null, fromBankName: null, toBankName: null, loanId: null,
  loanContribution: null, lentSharesTotal: null, budgetCategory: null, budgetImpactType: null, profileId: null, transferPairId: null, ...over,
});

describe("decimals", () => {
  it("divides once from the exact quotient, as BigDecimal.divide(d, scale, mode)", () => {
    expect(divideToScale(dec("1"), dec("8"), 2, "HALF_EVEN").toFixed(2)).toBe("0.12");
    expect(divideToScale(dec("3"), dec("8"), 2, "HALF_EVEN").toFixed(2)).toBe("0.38");
    expect(divideToScale(dec("1"), dec("8"), 2, "HALF_UP").toFixed(2)).toBe("0.13");
    expect(divideToScale(dec("-1"), dec("8"), 2, "HALF_UP").toFixed(2)).toBe("-0.13");
    expect(divideToScale(dec("-3"), dec("8"), 2, "HALF_EVEN").toFixed(2)).toBe("-0.38");
    expect(divideToScale(dec("2"), dec("3"), 4, "DOWN").toFixed(4)).toBe("0.6666");
    expect(() => divideToScale(dec("1"), dec("0"), 2, "HALF_UP")).toThrow();
  });

  it("rounds half away from zero for HALF_UP, to even for HALF_EVEN", () => {
    expect(setScale(dec("2.345"), 2, "HALF_UP").toFixed()).toBe("2.35");
    expect(setScale(dec("-2.345"), 2, "HALF_UP").toFixed()).toBe("-2.35");
    expect(setScale(dec("2.345"), 2, "HALF_EVEN").toFixed()).toBe("2.34");
  });

  it("keeps every digit of a huge amount", () => {
    expect(dec("123456789012345678.123456789").plus(dec("0.000000001")).toFixed()).toBe("123456789012345678.12345679");
    expect(() => dec("1e5")).toThrow();
  });
});

describe("money", () => {
  it("never adds two currencies", () => {
    expect(() => addMoney({ amount: dec("1"), currency: "INR" }, { amount: dec("1"), currency: "USD" })).toThrow();
    const totals = sumByCurrency([["INR", "1"], ["USD", "2"], ["INR", "3"]] as const, ([c]) => c, ([, a]) => dec(a));
    expect([...totals].map(([c, m]) => `${c}:${m.amount.toFixed()}`)).toEqual(["INR:4", "USD:2"]);
  });

  it("leaves out an amount with no rate instead of counting it at face value", async () => {
    const convert = rateConverter([{ sourceId: 1, fromCurrency: "USD", toCurrency: "INR", rate: "80", updatedAt: "2026-01-01T00:00" }]);
    const e = await convertedEstimate(new Map([["USD", dec("1")], ["EUR", dec("5")]]), "INR", convert);
    expect(e.total.toFixed()).toBe("80");
    expect([...e.leftOut]).toEqual([["EUR", dec("5")]]);
    // No inverse is made up: INR → USD has no stored rate.
    expect(convert(dec("80"), "INR", "USD")).toBeNull();
  });

  it("takes the newest of two rates for one pair", () => {
    const convert = rateConverter([
      { sourceId: 1, fromCurrency: "USD", toCurrency: "INR", rate: "80", updatedAt: "2026-02-01 00:00:00" },
      { sourceId: 2, fromCurrency: "USD", toCurrency: "INR", rate: "70", updatedAt: "2026-01-01T00:00" },
    ]);
    expect(convert(dec("1"), "USD", "INR")!.toFixed()).toBe("80");
  });
});

describe("dates", () => {
  it("does calendar arithmetic without a clock", () => {
    expect(toEpochDay("1970-01-01")).toBe(0);
    expect(ofEpochDay(toEpochDay("2028-02-29"))).toBe("2028-02-29");
    expect(plusDays("2027-02-28", 1)).toBe("2027-03-01");
    expect(plusDays("2028-02-28", 1)).toBe("2028-02-29");
    expect(daysBetween("2026-11-15", "2026-11-20")).toBe(5);
    expect(dayOfWeek("2026-11-20")).toBe(5); // a Friday
    expect(localDateTime("2026-11-20 23:59:59.5")).toBe("2026-11-20T23:59:59.500000");
    expect(localDateTime("2026-11-20T09:30")).toBe("2026-11-20T09:30:00.000000");
  });

  it("reads a date range as the app's query does: 23:59:59 is the last moment", () => {
    const rows = [
      tx({ sourceId: 1, dateTime: "2026-11-20 23:59:59" }),
      tx({ sourceId: 2, dateTime: "2026-11-20 23:59:59.5" }),
      tx({ sourceId: 3, dateTime: "2026-11-15 00:00:00" }),
      tx({ sourceId: 4, dateTime: "2026-11-16 00:00:00", isDeleted: true }),
    ];
    expect(between(rows, "2026-11-15", "2026-11-20").map((r) => r.sourceId)).toEqual([1, 3]);
  });
});

describe("ledger edges", () => {
  it("counts a refund larger than the spend as zero spend, not negative", () => {
    const b = breakdownByCurrency([
      tx({ amount: "10" }),
      tx({ sourceId: 2, amount: "25", transactionType: "INCOME", budgetImpactType: "DEDUCT_SPENT" }),
    ]);
    expect(b.get("INR")!.expenses.toFixed()).toBe("0");
    expect(b.get("INR")!.income.toFixed()).toBe("0");
  });

  it("keeps the first leg of a pair when both legs read as the destination", () => {
    const a = tx({ sourceId: 1, transactionType: "TRANSFER", transferPairId: "p", accountNumber: "2", toAccount: "2" });
    const b = tx({ sourceId: 2, transactionType: "TRANSFER", transferPairId: "p", accountNumber: "2", toAccount: "2" });
    expect(countingTransferPairsOnce([a, b], (t) => t).map((t) => t.sourceId)).toEqual([1]);
  });

  it("shrinks a single split to the counted amount", () => {
    const cut = withSplitsForTotals({
      transaction: tx({ amount: "100", lentSharesTotal: "40" }),
      splits: [{ sourceId: 1, transactionId: 1, category: "Food", amount: "100" }],
    });
    expect(cut!.splits[0]!.amount).toBe("60");
    // Nothing cut: the same object back.
    const whole = { transaction: tx({ amount: "5" }), splits: [] };
    expect(withSplitsForTotals(whole)).toBe(whole);
  });

  it("takes money back off both sides (#1525), and a cut row drops it", () => {
    const purchase = tx({ amount: "100", refundedTotal: "30" });
    const refund = tx({ sourceId: 2, amount: "50", transactionType: "INCOME", refundLinkedTotal: "30" });
    expect(countedAmount(purchase).toFixed()).toBe("70");
    expect(countedAmount(refund).toFixed()).toBe("20");
    const cut = forTotals(purchase)!;
    expect(cut).toMatchObject({ amount: "70", refundedTotal: null, refundLinkedTotal: null });
    expect(forTotals(cut)).toBe(cut);
    // Fully refunded: nothing counts. Over-refunded: never below zero.
    expect(forTotals(tx({ amount: "40", refundedTotal: "40" }))).toBeNull();
    expect(countedAmount(tx({ amount: "40", refundedTotal: "45", lentSharesTotal: "5" })).toFixed()).toBe("0");
    const b = breakdownByCurrency(allForTotals([purchase, refund]), false);
    expect(b.get("INR")!.expenses.toFixed()).toBe("70");
    expect(b.get("INR")!.income.toFixed()).toBe("20");
  });
});

describe("scoping edges", () => {
  it("ignores a wallet only by its marker, and never an unknown bank", () => {
    const ignored = new Set(["Wallet Co_WALLET", "Alpha Bank_1111"]);
    expect(isIgnored(ignored, "Wallet Co", null)).toBe(true);
    expect(isIgnored(ignored, "Alpha Bank", " ")).toBe(false);
    expect(isIgnored(ignored, null, "1111")).toBe(false);
    expect(isIgnored(ignored, "Alpha Bank", "9999", "1111")).toBe(true);
  });

  it("doesn't ignore a real account whose digits match an ignored account's card", () => {
    const account = { bankName: "Alpha Bank", accountLast4: "7700" } as BalanceRow;
    const keys = withLinkedCards(new Set(["Alpha Bank_1111"]), [{ bankName: "Alpha Bank", cardLast4: "7700", accountLast4: "1111" }], [account]);
    expect([...keys]).toEqual(["Alpha Bank_1111"]);
  });
});

describe("net worth edges", () => {
  const acct = (over: Partial<BalanceRow>): BalanceRow => ({
    sourceId: 1, bankName: "A", accountLast4: "1", balance: "0", timestamp: "2026-11-01T00:00", isCreditCard: false,
    sourceType: "MANUAL", accountType: "SAVINGS", currency: "INR", profileId: 1, includeInNetWorth: true, isHidden: false, isArchived: false, ...over,
  });

  it("puts the currency with most accounts first, and a lent-only currency gets its own total", () => {
    const totals = netWorthTotals(
      [acct({ currency: "USD", balance: "1" }), acct({ balance: "5" }), acct({ balance: "6", accountType: "loan" })],
      { lent: new Map([["EUR", dec("3")]]), borrowed: new Map() },
    );
    expect(totals.map((t) => `${t.currency}:${t.net.toFixed()}`)).toEqual(["INR:-1", "USD:1", "EUR:3"]);
  });

  it("plots one point a day when history is shorter than a month end", () => {
    expect(trendPoints("SIX_MONTHS", "2026-11-03", "2026-11-01")).toEqual(["2026-11-01", "2026-11-02", "2026-11-03"]);
    expect(trendPoints("ONE_YEAR", "2026-11-03", null).length).toBe(13);
  });
});

describe("formatting the phone's way where the JVM golden can't", () => {
  it("groups rupees in lakhs and crores, as Android's ICU does for en-IN", () => {
    expect(formatCurrency(dec("1234567.891"), "INR")).toBe("₹12,34,567.89");
    expect(formatCurrency(dec("-99999999.995"), "INR")).toBe("-₹10,00,00,000");
    expect(formatCurrency(dec("100000"), "NPR")).toBe("₨1,00,000");
    expect(formatCurrency(dec("-123456"), "PKR")).toBe("Rs-1,23,456");
    // Other currencies keep groups of three.
    expect(formatCurrency(dec("1234567"), "USD")).toBe("$1,234,567");
  });

  it("formats an unknown code with the code itself", () => {
    expect(formatCurrency(dec("12.5"), "ABC")).toBe("ABC 12.50");
    expect(resolveAccountCurrency("MANUAL", "USD", "Any Bank")).toBe("USD");
    expect(resolveAccountCurrency(null, "USD", "Not A Parser")).toBe("USD");
  });
});

describe("analytics summary", () => {
  it("rolls sub-categories into their parent and nets refunds per category, floored at zero", async () => {
    const categories = [{ sourceId: 1, name: "Food", parentId: null }, { sourceId: 2, name: "Groceries", parentId: 1 }, { sourceId: 3, name: "Fuel", parentId: null }];
    const rows = [
      tx({ sourceId: 1, amount: "100", category: "Groceries" }),
      tx({ sourceId: 2, amount: "50", category: "Fuel" }),
      tx({ sourceId: 3, amount: "70", transactionType: "INCOME", budgetImpactType: "DEDUCT_SPENT", budgetCategory: "Fuel" }),
    ].map((transaction) => ({ transaction, splits: [] }));
    const s = await analyticsSummary({ scoped: rows, filter: "EXPENSE", categoryFilter: null, categories, amountOf: (_, a) => a, unified: false });
    expect(s.total.toFixed()).toBe("80");
    expect(s.categories.map((c) => `${c.name}:${c.amount.toFixed()}:${c.percentage}`)).toEqual(["Food:100:100", "Fuel:0:0"]);
    expect(s.refundNettedFromTotal.toFixed()).toBe("70");
    expect(s.average.toFixed(2)).toBe("40.00");
  });
});
