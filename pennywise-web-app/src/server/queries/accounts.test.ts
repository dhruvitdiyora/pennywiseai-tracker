import { beforeAll, describe, expect, it } from "vitest";
import type { Db } from "../db";
import { GOLDEN_USER as U, goldenDb, goldenFigures } from "../testing";
import { accountDetail, accountsView, rangeStarts } from "./accounts";
import { accountLabel } from "./common";

it("names an account by its alias, its digits, or the bank alone when there are none", () => {
  expect(accountLabel({ bankName: "Alpha Bank", accountLast4: "1111" })).toBe("Alpha Bank ••1111");
  expect(accountLabel({ bankName: "Alpha Bank", accountLast4: "1111", alias: "Daily" })).toBe("Daily");
  for (const accountLast4 of ["", " ", "WALLET"]) expect(accountLabel({ bankName: "Manual Entry", accountLast4 })).toBe("Manual Entry");
});

describe("accounts on the golden backup", () => {
  let db: Db;
  beforeAll(async () => { db = await goldenDb(); });

  it("lists what net worth counts in type and group sections, the rest apart", async () => {
    const want = goldenFigures("networth.all.withLoans");
    const v = (await accountsView(db, U))!;
    const counted = v.sections.flatMap((s) => s.accounts.map((a) => a.key));
    expect([...counted].sort()).toEqual(want.accounts!.split(",").sort());
    expect(v.notCounted.map((a) => a.key)).toEqual(want.notCounted!.split(","));
    expect(v.ignored.map((a) => a.key)).toEqual(["Epsilon Bank_7777"]);
    expect(v.archived.map((a) => a.key)).toEqual(["Delta Bank_5555"]);
    expect(v.sections.map((s) => s.title)).toEqual(["Bank accounts", "Credit cards", "Loan accounts"]);
    expect(v.count).toBe(11);
    // Each account's balance in its own currency, never summed across.
    const alpha = v.sections[0]!.accounts.find((a) => a.key === "Alpha Bank_1111")!;
    expect([alpha.balance, alpha.currency]).toEqual(["70000.25", "INR"]);
    const card = v.sections[1]!.accounts[0]!;
    expect([card.key, card.balance, card.isCard]).toEqual(["Alpha Bank_2222", "12000.50", true]);
    expect(v.sections.flatMap((s) => s.accounts).find((a) => a.key === "Delta Bank_6666")?.hidden).toBe(true);
    // Totals per currency, as the app's net worth.
    expect(v.totals.map((t) => t.currency).join(",")).toBe(want.currencies);
    for (const t of v.totals) {
      for (const k of ["assets", "cards", "loans", "receivables", "payables", "net"] as const) {
        const w = want[`${t.currency}.${k}`]!;
        expect(t[k].toFixed(w.includes(".") ? w.length - w.indexOf(".") - 1 : 0), `${t.currency}.${k}`).toBe(w);
      }
    }
  });

  it("shows one account's balance history and its transactions", async () => {
    const d = (await accountDetail(db, U, "Alpha Bank_1111", { range: "all" }))!;
    expect(d.history.map((h) => h.balance)).toEqual(["40000", "50000", "60000", "55000", "70000.25"]);
    expect(d.rows.every((r) => r.id !== 14)).toBe(true); // deleted rows never show
    expect(d.count).toBeGreaterThan(20);
    expect(d.countsInNetWorth).toBe(true);
    expect((await accountDetail(db, U, "Zeta Bank_8888"))!.countsInNetWorth).toBe(false);
    expect(await accountDetail(db, U, "Nope_0000")).toBeNull();
    // The chart reaches a little further back than the period: two months for 30 days.
    expect((await accountDetail(db, U, "Alpha Bank_1111"))!.history.map((h) => h.balance)).toEqual(["60000", "55000", "70000.25"]);
    const page2 = (await accountDetail(db, U, "Alpha Bank_1111", { page: "9" }))!;
    expect(page2.page).toBe(1);
  });

  // Worked out by hand from the rows of backup.json, made at 2026-11-20 08:00.
  it("totals what came in and went out in the period, as the app's account page", async () => {
    const totals = async (key: string, range?: string) => {
      const d = (await accountDetail(db, U, key, range ? { range } : {}))!;
      const t = d.totals;
      return [d.range, t.currency, t.income.toFixed(2), t.expenses.toFixed(2), t.net.toFixed(2), t.estimated, t.leftOut.join()];
    };
    // Every income and expense filed under it counts here, loans and excluded rows too; deleted and later ones don't.
    expect(await totals("Alpha Bank_1111")).toEqual(["30d", "INR", "55500.00", "10277.50", "45222.50", false, ""]);
    expect(await totals("Alpha Bank_1111", "7d")).toEqual(["7d", "INR", "55000.00", "8377.50", "46622.50", false, ""]);
    // All time has the 500 and 48,000, 150 of October, and the rows dated after the backup.
    expect(await totals("Alpha Bank_1111", "all")).toEqual(["all", "INR", "104150.00", "15567.50", "88582.50", false, ""]);
    expect(await totals("Alpha Bank_1111", "nope")).toEqual(await totals("Alpha Bank_1111"));
    // Its own currency; card spend is not an expense of the card's page.
    expect(await totals("Beta Bank_3333")).toEqual(["30d", "USD", "90.00", "100.99", "-10.99", false, ""]);
    expect(await totals("Alpha Bank_2222")).toEqual(["30d", "INR", "0.00", "0.00", "0.00", false, ""]);
  });

  it("counts a period back from now, a month's last day for a day it hasn't", () => {
    expect(rangeStarts("3m", "2026-05-31T10:30:00.000000").from).toBe("2026-02-28T10:30:00.000000");
    expect(rangeStarts("30d", "2026-03-10T10:30:00.000000")).toEqual({ from: "2026-02-08T10:30:00.000000", chartFrom: "2026-01-10T10:30:00.000000" });
    expect(rangeStarts("1y", "2026-12-15T08:00:00.000000")).toEqual({ from: "2025-12-15T08:00:00.000000", chartFrom: "2025-09-15T08:00:00.000000" });
    expect(rangeStarts("all", "2026-12-15T08:00:00.000000")).toEqual({ from: null, chartFrom: null });
  });
});
