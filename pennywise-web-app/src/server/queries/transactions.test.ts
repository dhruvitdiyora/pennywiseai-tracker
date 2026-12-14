import { beforeAll, describe, expect, it } from "vitest";
import { type Dec, dec } from "@/core/decimal";
import type { Db } from "../db";
import * as s from "../db/schema";
import { GOLDEN_USER as U, addUser, goldenDb, goldenFigures, testDb } from "../testing";
import { importInfo } from "../db/schema";
import { csvCell, dayTotal, transactionDetail, transactionList, transactionsCsv } from "./transactions";

/** The golden figure at the scale the app wrote it. */
const asIn = (want: string, d: Dec | undefined) => (d == null ? undefined : d.toFixed(want.includes(".") ? want.length - want.indexOf(".") - 1 : 0));

describe("transaction list on the golden backup", () => {
  let db: Db;
  beforeAll(async () => { db = await goldenDb(); });

  it("lists this cycle's tracked rows as Home counts them, totalled per currency", async () => {
    const want = goldenFigures("home.personal.cardOff");
    const view = (await transactionList(db, U, { from: want["window.start"], to: "2026-11-20", profile: "1" }))!;
    expect(view.rows.map((r) => r.id).sort((a, b) => a - b).join(",")).toBe(want["rows.tracked"]);
    for (const c of view.totals.currencies) {
      const t = view.totals.byCurrency.get(c)!;
      expect(asIn(want[`income.${c}`]!, t.income), `income ${c}`).toBe(want[`income.${c}`]);
      expect(asIn(want[`expenses.${c}`]!, t.expenses), `expenses ${c}`).toBe(want[`expenses.${c}`]);
      expect(asIn(want[`net.${c}`]!, t.net), `net ${c}`).toBe(want[`net.${c}`]);
    }
    const golden = Object.keys(want).filter((k) => k.startsWith("income.")).map((k) => k.slice(7));
    expect([...view.totals.currencies].sort()).toEqual(golden.sort());
  });

  it("gives each day its own net, per currency, which add up to the list's unless refunds outdo the spending", async () => {
    const view = (await transactionList(db, U, { period: "all", profile: "all" }))!;
    expect([view.pages, view.days.size > 10]).toEqual([1, true]);
    const days = new Map([...view.days].flatMap(([day, t]) => t.net.map(([c, net]): [string, Dec] => [`${day} ${c}`, net])));
    for (const c of view.totals.currencies) {
      const sum = [...days].filter(([k]) => k.endsWith(` ${c}`)).reduce((t, [, net]) => t.plus(net), dec("0"));
      // USD: a 60 refund against 45.99 spent. The list floors spending at zero; the days show the rest.
      expect(sum.toFixed(), c).toBe(c === "USD" ? "14.01" : view.totals.byCurrency.get(c)!.net.toFixed());
      if (c === "USD") expect(view.totals.byCurrency.get(c)!.net.toFixed()).toBe("0");
    }
  });

  it("shows a day's refund as money in, as the phone does, though the list takes it off spending", async () => {
    const view = (await transactionList(db, U, { period: "all", profile: "all" }))!;
    const row = { ...(await transactionDetail(db, U, view.rows.find((r) => r.type === "INCOME" && !r.partlyCounted)!.id))!.tx, currency: "INR" } as Parameters<typeof dayTotal>[0][number];
    const refund = { ...row, amount: "150", budgetImpactType: "DEDUCT_SPENT" };
    const spent = { ...row, amount: "40", budgetImpactType: null, transactionType: "EXPENSE" };
    expect(dayTotal([refund]).net.map(([c, n]) => [c, n.toFixed()])).toEqual([["INR", "150"]]);
    expect(dayTotal([refund, spent]).net.map(([c, n]) => [c, n.toFixed()])).toEqual([["INR", "110"]]);
    expect(dayTotal([refund, spent]).inOut.map((x) => [x.moneyIn.toFixed(), x.moneyOut.toFixed()])).toEqual([["150", "40"]]);
    expect(dayTotal([refund, { ...spent, currency: "USD" }]).net.map(([c, n]) => [c, n.toFixed()])).toEqual([["INR", "150"], ["USD", "-40"]]);
  });

  it("never shows deleted rows, and keeps ignored accounts out", async () => {
    const view = (await transactionList(db, U, { profile: "all", period: "all" }))!;
    const ids = view.rows.map((r) => r.id);
    expect(ids).not.toContain(14); // deleted
    expect(ids).not.toContain(17); // Epsilon Bank_7777 is ignored
    expect(ids).not.toContain(18); // and so is its debit card, 7700
    expect(view.count).toBe(50);
    const times = view.rows.map((r) => r.dateTime);
    expect(times).toEqual([...times].sort().reverse()); // newest first
  });

  it("filters by type, category, account, currency, search and date", async () => {
    const ids = async (sp: Record<string, string>) => (await transactionList(db, U, { profile: "all", period: "all", ...sp }))!.rows.map((r) => r.id).sort((a, b) => a - b);
    expect(await ids({ type: "CREDIT" })).toEqual([6, 37]);
    expect(await ids({ currency: "USD" })).toEqual([3, 29, 30, 41, 51, 52]);
    expect(await ids({ account: "Beta Bank_3333", type: "INCOME" })).toEqual([41, 52]);
    expect(await ids({ from: "2026-11-20", to: "2026-11-20" })).toEqual([45]); // 23:59:59.5 is past the day's end
    expect(await ids({ type: "nonsense", currency: "JPY" })).toEqual([22, 23]);
    expect((await ids({ q: "1200.5" }))).toEqual([2]);
    // 23 is filed under Others but split, part of it Transport.
    expect(await ids({ category: "transport", from: "2026-11-01" })).toEqual([20, 21, 23, 25, 38]);
    expect((await transactionList(db, U, { profile: "2", period: "all" }))!.rows.map((r) => r.id).sort((a, b) => a - b)).toEqual([20, 21, 31]);
  });

  it("opens on this cycle, and resolves the other periods", async () => {
    const window = async (sp: Record<string, string>) => {
      const f = (await transactionList(db, U, { profile: "all", ...sp }))!.filters;
      return [f.period, f.from, f.to];
    };
    const cycle = await window({});
    expect(cycle[0]).toBe("cycle");
    expect(cycle[1]! <= "2026-11-20" && "2026-11-20" <= cycle[2]!).toBe(true);
    expect((await window({ period: "last" }))[2]! < cycle[1]!).toBe(true);
    expect(await window({ period: "fy" })).toEqual(["fy", "2026-04-01", "2026-11-20"]);
    expect(await window({ period: "all" })).toEqual(["all", null, null]);
    expect(await window({ period: "last", from: "2026-11-02" })).toEqual(["custom", "2026-11-02", null]);
    expect((await window({ period: "nonsense" }))[0]).toBe("cycle");
  });

  it("shows and totals only the category's share of a split row", async () => {
    // Row 12 (3,000, a 1,234.56 loan part) is split Groceries 1,000.01 / Shopping 1,999.99.
    const counted = goldenFigures("counted");
    const view = (await transactionList(db, U, { profile: "all", category: "Groceries", from: "2026-11-15", to: "2026-11-20" }))!;
    expect(view.rows.map((r) => [r.id, r.amount])).toEqual([[12, "1000.01"], [2, "1200.5"]]);
    const expenses = view.totals.byCurrency.get("INR")!.expenses;
    expect(expenses.toFixed(2)).toBe(dec(counted["12.split.1"]!).plus(dec("1200.50")).toFixed(2));
  });

  it("shows a row's splits, account and transfer pair", async () => {
    const d = (await transactionDetail(db, U, 7))!;
    expect(d.tx.transactionType).toBe("TRANSFER");
    expect(d.account?.key).toBe("Alpha Bank_1111");
    if (d.tx.transferPairId) expect(d.pair.map((p) => p.id)).toContain(8);
    expect(await transactionDetail(db, U, 14)).toBeNull(); // deleted
    expect(await transactionDetail(db, U, 99999)).toBeNull();
    const loan = (await transactionDetail(db, U, 9))!;
    expect(loan.counted).toBe("0");
  });

  it("exports the filtered list with plain amounts and a currency column", async () => {
    const csv = await transactionsCsv(db, U, { profile: "all", period: "all", currency: "USD" });
    const lines = csv.trim().split("\r\n");
    expect(lines[0]).toBe("Date,Merchant,Category,Type,Amount,Currency,Account,Description,Reference,Tags");
    expect(lines).toHaveLength(7);
    expect(lines.slice(1).every((l) => l.split(",")[5] === "USD")).toBe(true);
    expect(csv).toContain(",45.99,USD,");
  });
});

describe("csv cells", () => {
  it("defuses formulas and quotes what needs it", () => {
    expect(csvCell("=SUM(A1)")).toBe("'=SUM(A1)");
    expect(csvCell("+1")).toBe("'+1");
    expect(csvCell("-5")).toBe("'-5");
    expect(csvCell("@x")).toBe("'@x");
    expect(csvCell("\tx")).toBe("'\tx");
    expect(csvCell("\rx")).toBe("\"'\rx\"");
    expect(csvCell('a "b", c')).toBe('"a ""b"", c"');
    expect(csvCell("12.50")).toBe("12.50");
  });
});

describe("speed with 20,000 transactions", () => {
  let db: Db;
  beforeAll(async () => {
    db = await testDb();
    await addUser(db, U);
    const banks = ["Alpha Bank", "Beta Bank", "Gamma Bank"];
    const rows = Array.from({ length: 20_000 }, (_, i) => ({
      userId: U, sourceId: i + 1, transactionHash: `h${i}`, amount: `${(i % 997) + 1}.${String(i % 100).padStart(2, "0")}`,
      currency: i % 10 === 0 ? "USD" : "INR", merchantName: `Merchant ${i % 400}`, category: ["Food", "Shopping", "Transport", "Others"][i % 4]!,
      transactionType: ["EXPENSE", "EXPENSE", "INCOME", "CREDIT", "TRANSFER"][i % 5]!,
      dateTime: `20${24 + (i % 3)}-${String((i % 12) + 1).padStart(2, "0")}-${String((i % 28) + 1).padStart(2, "0")} 10:00:00`,
      description: i % 7 === 0 ? `note ${i}` : null, bankName: banks[i % 3]!, accountNumber: String(1000 + (i % 3)),
      isRecurring: false, isDeleted: i % 50 === 0, excludedFromAnalytics: false,
    }));
    for (let i = 0; i < rows.length; i += 1000) await db.insert(s.transactions).values(rows.slice(i, i + 1000));
    await db.insert(importInfo).values({ userId: U, importedAt: new Date(), backupCreated: "2026-11-20T08:00:00", format: "PennyWise Backup v1.3", appVersion: "", databaseVersion: 1, counts: {}, settings: {} });
  });

  const timed = async (sp: Record<string, string>) => {
    await transactionList(db, U, sp); // warm-up
    const start = performance.now();
    const view = await transactionList(db, U, sp);
    return { ms: performance.now() - start, view: view! };
  };

  it("answers the list in under 300 ms", async () => {
    const { ms, view } = await timed({ period: "all" });
    console.info(`list of ${view.count} rows: ${ms.toFixed(0)} ms`);
    expect(view.count).toBe(19_600);
    expect(view.rows).toHaveLength(50);
    expect(ms).toBeLessThan(300);
  });

  it("answers a search in under 300 ms", async () => {
    const { ms, view } = await timed({ q: "merchant 12", period: "all" });
    console.info(`search, ${view.count} hits: ${ms.toFixed(0)} ms`);
    expect(view.count).toBeGreaterThan(0);
    expect(ms).toBeLessThan(300);
  });
});

