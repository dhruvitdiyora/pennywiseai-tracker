import { beforeAll, describe, expect, it } from "vitest";
import type { Db } from "../db";
import { GOLDEN_USER as U, goldenDb, goldenFigures } from "../testing";
import { accountDetail, accountsView } from "./accounts";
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
    const d = (await accountDetail(db, U, "Alpha Bank_1111"))!;
    expect(d.history.map((h) => h.balance)).toEqual(["40000", "50000", "60000", "55000", "70000.25"]);
    expect(d.rows.every((r) => r.id !== 14)).toBe(true); // deleted rows never show
    expect(d.count).toBeGreaterThan(20);
    expect(d.countsInNetWorth).toBe(true);
    expect((await accountDetail(db, U, "Zeta Bank_8888"))!.countsInNetWorth).toBe(false);
    expect(await accountDetail(db, U, "Nope_0000")).toBeNull();
    const page2 = (await accountDetail(db, U, "Alpha Bank_1111", { page: "9" }))!;
    expect(page2.page).toBe(1);
  });
});
