import { describe, expect, it } from "vitest";
import { rateConverter } from "./rates";
import type { SplitRow, TransactionRow } from "./rows";
import {
  CategorySplitShares, currencyGroupedTotals, filterableCategories, filterByCategories, filterBySearch, filterByTag, filterByType,
  resolveFilteredTotals, rowsOfAccount, sortCurrencies,
} from "./transactions";

let next = 1;
const tx = (over: Partial<TransactionRow & { description: string | null; reference: string | null }>) => ({
  sourceId: next++, amount: "100", currency: "INR", merchantName: "Shop", category: "Food", transactionType: "EXPENSE",
  dateTime: "2026-11-01T10:00:00", bankName: null, accountNumber: null, isRecurring: false, isDeleted: false,
  excludedFromAnalytics: false, fromAccount: null, toAccount: null, fromBankName: null, toBankName: null, loanId: null,
  loanContribution: null, lentSharesTotal: null, budgetCategory: null, budgetImpactType: null, profileId: null, transferPairId: null,
  description: null, reference: null, ...over,
});
const split = (sourceId: number, transactionId: number, category: string, amount: string): SplitRow => ({ sourceId, transactionId, category, amount });
const fixed = (m: Map<string, { [k: string]: unknown }>) => Object.fromEntries([...m].map(([c, t]) => [c, Object.fromEntries(Object.entries(t).map(([k, v]) => [k, typeof v === "object" ? String(v) : v]))]));

describe("transaction list filters", () => {
  it("matches a split row by its splits' categories, case ignored", () => {
    const a = tx({ category: "Food" }), b = tx({ category: "Others" }), c = tx({ category: "food" });
    const splits = [split(1, b.sourceId, "Food", "40"), split(2, b.sourceId, "Others", "60"), split(3, a.sourceId, "Travel", "100")];
    expect(filterByCategories([a, b, c], new Set(["FOOD"]), splits).map((t) => t.sourceId)).toEqual([b.sourceId, c.sourceId]);
  });

  it("shows and totals only a split row's share in the filter", () => {
    const t = tx({ amount: "10000", category: "Others" });
    const shares = new CategorySplitShares(new Set(["Shopping"]), [split(1, t.sourceId, "Others", "7000"), split(2, t.sourceId, "Shopping", "3000")]);
    expect(shares.shownAmount(t).toFixed()).toBe("3000");
    expect(shares.forTotals(t)!.amount).toBe("3000");
    // a loan part shrinks the splits in proportion first
    const lent = { ...t, loanId: 1, loanContribution: "5000" };
    expect(shares.forTotals(lent)!.amount).toBe("1500");
    expect(new CategorySplitShares(new Set(["Shopping"]), []).shownAmount(t).toFixed()).toBe("10000");
  });

  it("searches merchant, description, reference, tags, alias and amount", () => {
    const rows = [
      tx({ merchantName: "Corner Cafe" }), tx({ description: "team lunch" }), tx({ reference: "REF-77" }),
      tx({ amount: "1000.00", merchantName: "X" }), tx({ merchantName: "AMZN" }), tx({ merchantName: "Plain" }),
    ];
    const tags = new Map([[rows[5]!.sourceId, ["Holiday"]]]);
    const alias = new Map([["AMZN", "Online store"]]);
    const find = (q: string) => filterBySearch(rows, q, tags, alias).map((t) => rows.indexOf(t));
    expect(find("cafe")).toEqual([0]);
    expect(find("LUNCH")).toEqual([1]);
    expect(find("ref-7")).toEqual([2]);
    expect(find("1,000")).toEqual([3]);
    expect(find("1000.00")).toEqual([3]);
    expect(find("online")).toEqual([4]);
    expect(find("holi")).toEqual([5]);
    expect(find("  ")).toHaveLength(rows.length);
    expect(find("1,000x")).toEqual([]);
  });

  it("filters by type, tag and lists the categories with their parents", () => {
    const rows = [tx({ transactionType: "EXPENSE" }), tx({ transactionType: "CREDIT", category: "Coffee" }), tx({ transactionType: "INCOME", category: "Salary" })];
    expect(filterByType(rows, "SPENDING")).toHaveLength(2);
    expect(filterByType(rows, "ALL")).toHaveLength(3);
    const tags = new Map([[rows[2]!.sourceId, ["Work"]]]);
    expect(filterByTag(rows, "work", tags)).toEqual([rows[2]]);
    expect(filterByTag(rows, null, tags)).toHaveLength(3);
    expect(filterableCategories(rows, [split(9, rows[0]!.sourceId, "Groceries", "1"), split(10, 999, "Ghost", "1")], new Map([["Coffee", "Food"]])))
      .toEqual(["Coffee", "Food", "Groceries", "Salary"]);
  });

  it("sorts currencies INR first", () => {
    expect(sortCurrencies(["USD", "EUR", "INR", "USD"])).toEqual(["INR", "EUR", "USD"]);
  });
});

describe("transaction list totals", () => {
  const rows = [
    tx({ amount: "1000", transactionType: "INCOME" }),
    tx({ amount: "300", transactionType: "INCOME", budgetImpactType: "DEDUCT_SPENT" }),
    tx({ amount: "200", transactionType: "EXPENSE" }),
    tx({ amount: "500", transactionType: "EXPENSE", loanId: 3, loanContribution: "500" }), // a loan: listed, not counted
    tx({ amount: "50", transactionType: "CREDIT" }),
    tx({ amount: "70", transactionType: "TRANSFER", transferPairId: "p", accountNumber: "1", fromAccount: "1", toAccount: "2" }),
    tx({ amount: "70", transactionType: "TRANSFER", transferPairId: "p", accountNumber: "2", fromAccount: "1", toAccount: "2" }),
    tx({ amount: "9.99", currency: "USD", transactionType: "EXPENSE" }),
    tx({ amount: "5", currency: "EUR", transactionType: "INVESTMENT" }),
  ];

  it("totals each currency on its own and never across", () => {
    const g = currencyGroupedTotals(rows);
    expect(g.currencies).toEqual(["INR", "EUR", "USD"]);
    expect(fixed(g.byCurrency as never)).toEqual({
      INR: { currency: "INR", income: "1000", expenses: "0", credit: "50", transfer: "70", investment: "0", net: "1000", transactionCount: 6 },
      EUR: { currency: "EUR", income: "0", expenses: "0", credit: "0", transfer: "0", investment: "5", net: "0", transactionCount: 1 },
      USD: { currency: "USD", income: "0", expenses: "9.99", credit: "0", transfer: "0", investment: "0", net: "-9.99", transactionCount: 1 },
    });
    expect(g.transactionCount).toBe(8);
  });

  it("gives one figure only by converting, and names what had no rate", async () => {
    const convert = rateConverter([{ sourceId: 1, fromCurrency: "USD", toCurrency: "INR", rate: "80", updatedAt: "2026-11-01T00:00:00" }]);
    const g = currencyGroupedTotals(rows);
    const unified = await resolveFilteredTotals(g, "INR", true, convert);
    expect(unified.expenses.toFixed()).toBe("799.2");
    expect(unified.investment.toFixed()).toBe("0");
    expect(unified.leftOut).toEqual(["EUR"]);
    const usd = await resolveFilteredTotals(g, "USD", false, convert);
    expect(usd.expenses.toFixed()).toBe("9.99");
    expect((await resolveFilteredTotals(g, "JPY", false, convert)).transactionCount).toBe(0);
  });
});

describe("an account's own rows", () => {
  const account = { bankName: "Demo Bank", accountLast4: "1111" };
  const of = (...rows: ReturnType<typeof tx>[]) => rowsOfAccount(rows, account).map((r) => r.sourceId);
  const own = { bankName: "Demo Bank", accountNumber: "1111" };

  it("are those filed under it, or under its bank with no account", () => {
    const a = tx(own), b = tx({ bankName: "Demo Bank" }), c = tx({ bankName: "Demo Bank", accountNumber: "2222" }), d = tx({});
    expect(of(a, b, c, d)).toEqual([a.sourceId, b.sourceId]);
  });

  it("and a transfer that names it, unless it has its own row for it or the pair is marked", () => {
    const into = { transactionType: "TRANSFER", bankName: "Other Bank", accountNumber: "9999", toBankName: "Demo Bank", toAccount: "1111" };
    const alone = tx(into);
    expect(of(alone)).toEqual([alone.sourceId]);
    expect(of(tx({ ...into, transferPairId: "p" }))).toEqual([]);
    expect(of(tx({ ...into, toBankName: null }))).toEqual([]);
    const credit = tx({ ...own, transactionType: "INCOME", amount: "100.00", dateTime: "2026-11-01T11:00:00" });
    expect(of(tx(into), credit)).toEqual([credit.sourceId]);
    // Later than an hour, or money the other way: another payment.
    const late = { ...credit, dateTime: "2026-11-01T11:00:01" }, spent = { ...credit, transactionType: "EXPENSE" };
    expect(of(alone, late)).toEqual([alone.sourceId, late.sourceId]);
    expect(of(alone, spent)).toEqual([alone.sourceId, spent.sourceId]);
  });
});
