import { readFileSync } from "node:fs";
import { eq } from "drizzle-orm";
import { beforeAll, describe, expect, it } from "vitest";
import { type Db } from "../db";
import { importInfo } from "../db/schema";
import { GOLDEN_USER as U, goldenDb } from "../testing";
import { analyticsView, periodWindow } from "./analytics";

const cases = (JSON.parse(readFileSync("fixtures/golden/expected.json", "utf8")) as {
  cases: Record<string, { params: Record<string, string>; figures: Record<string, string> }>;
}).cases;
const analyticsCases = Object.entries(cases).filter(([name]) => name.startsWith("analytics."));
const scaled = (want: string, value: { toFixed: (n?: number) => string }) => value.toFixed(want.includes(".") ? want.length - want.indexOf(".") - 1 : 0);

describe("analytics on the golden backup", () => {
  let db: Db;
  beforeAll(async () => { db = await goldenDb(); });

  it.each(analyticsCases)("%s: the same rows, amounts and refunds as the app", async (_, c) => {
    const p = c.params;
    const f = c.figures;
    for (const category of [null, "Food"]) {
      const v = (await analyticsView(db, U, {
        period: "cycle", type: p.filter!, profile: p.profileId!, cur: p.currency!, unified: p.unified === "true" ? "1" : "0",
        ...(category ? { category } : {}),
      }))!;
      expect(`${v.window[0]}..${v.window[1]}`).toBe(f.window);
      const q = `refunds.${category ?? "any"}.day.`;
      const days = Object.fromEntries([...v.summary.refundsByDay].map(([d, a]) => [d, scaled(f[q + d] ?? "0", a)]));
      const wantDays = Object.fromEntries(Object.entries(f).filter(([k]) => k.startsWith(q)).map(([k, a]) => [k.slice(q.length), a]));
      expect(days, `refunds by day, ${category ?? "any"}`).toEqual(wantDays);
      if (category) continue;
      expect(v.summary.rows.map((r) => r.sourceId).join(",")).toBe(f.rows);
      for (const r of v.summary.rows) expect(scaled(f[`row.${r.sourceId}.amount`]!, { toFixed: (n) => Number(r.amount).toFixed(n) })).toBe(f[`row.${r.sourceId}.amount`]);
    }
  });

  it("defaults to this cycle, the app's type view and the backup's profile and currency", async () => {
    const v = (await analyticsView(db, U))!;
    expect([v.period, v.type, v.profile, v.currency, v.unified]).toEqual(["cycle", "EXPENSE", 1, "INR", false]);
    expect(v.window).toEqual(["2026-11-15", "2026-12-14"]);
    expect(v.bucket).toBe("DAY");
    // Days run from the window's start to the backup's date, not past it.
    expect(v.trend.map((t) => t.date)).toEqual(["2026-11-15", "2026-11-16", "2026-11-17", "2026-11-18", "2026-11-19", "2026-11-20"]);
    // Category bars, the trend and the heatmap all come from the same counted rows.
    // Row 43 (100, dated after the backup) is in the cycle's total but past the trend's last day.
    const trendTotal = v.trend.reduce((s, t) => s.plus(t.amount), v.summary.total.minus(v.summary.total));
    expect([trendTotal.toFixed(2), v.summary.total.toFixed(2)]).toEqual(["13515.94", "13615.94"]);
    expect(v.summary.categories.length).toBeGreaterThan(0);
    expect(v.summary.merchants.length).toBeGreaterThan(0);
  });

  it("lists what unified mode leaves out for lack of a rate", async () => {
    const v = (await analyticsView(db, U, { unified: "1", cur: "INR", profile: "all" }))!;
    expect(v.leftOut).toEqual(["EUR"]);
  });

  // Worked out by hand from the rows of backup.json.
  it("sets this cycle against the same days of the last one, and against the five before", async () => {
    const v = (await analyticsView(db, U))!;
    const h = v.history!;
    expect(h.kind).toBe("CYCLE");
    expect(h.periods.map((p) => [p.start, p.amount.toFixed(2), p.hasData])).toEqual([
      ["2026-06-15", "0.00", false], ["2026-07-15", "0.00", false], ["2026-08-15", "0.00", false],
      ["2026-09-15", "0.00", false], // only loans: nothing that counts
      ["2026-10-15", "3650.00", true], // 2,300 + 900 + (1,000 − 400 back) − 150 refund
      ["2026-11-15", "13615.94", true],
    ]);
    // 13,515.94 up to 20 November against 2,300 − 150 from 15 to 20 October.
    expect([h.change!.percent.toFixed(), h.change!.isUp, h.change!.toDate, h.change!.previous.start]).toEqual(["529", true, true, "2026-10-15"]);
    expect(v.forecast).toBeNull(); // day 6 of the cycle
  });

  it("compares a finished cycle with the whole one before, and other periods with nothing", async () => {
    const last = (await analyticsView(db, U, { period: "last" }))!;
    expect(last.history!.periods.at(-1)!.amount.toFixed(2)).toBe("3650.00");
    expect(last.history!.change).toBeNull(); // nothing was spent in the one before
    expect(last.forecast).toBeNull();
    const fy = (await analyticsView(db, U, { period: "fy" }))!;
    expect([fy.window, fy.history!.kind, fy.history!.periods.map((p) => p.start.slice(0, 4))]).toEqual([["2026-04-01", "2026-11-20"], "FINANCIAL_YEAR", ["2021", "2022", "2023", "2024", "2025", "2026"]]);
    expect((await analyticsView(db, U, { period: "3m" }))!.history).toBeNull();
    const food = (await analyticsView(db, U, { category: "Food" }))!;
    // The 150 refund is for the Food budget.
    expect(food.history!.periods.slice(-2).map((p) => p.amount.toFixed(2))).toEqual(["2150.00", food.summary.total.toFixed(2)]);
  });

  it("forecasts from the cycle's seventh day, in the spend views", async () => {
    const own = await goldenDb();
    await own.update(importInfo).set({ backupCreated: "2026-11-22T10:00:00", importedAt: new Date() }).where(eq(importInfo.userId, U));
    const v = (await analyticsView(own, U))!;
    // 13,515.94 in 8 days, over a cycle of 30; row 43 is dated later and isn't pace.
    expect([v.forecast!.projected.toFixed(), v.forecast!.periodEnd, v.forecast!.usual]).toEqual(["50685", "2026-12-14", null]);
    expect((await analyticsView(own, U, { type: "income" }))!.forecast).toBeNull();
  });

  it("works out each period's days", () => {
    expect(periodWindow("last", "2026-11-20", 15, null, null)).toEqual(["2026-10-15", "2026-11-14"]);
    expect(periodWindow("fy", "2026-11-20", 15, null, null)).toEqual(["2026-04-01", "2026-11-20"]);
    expect(periodWindow("fy", "2027-03-31", 15, null, null)).toEqual(["2026-04-01", "2027-03-31"]);
    expect(periodWindow("3m", "2026-11-20", 15, null, null)).toEqual(["2026-09-01", "2026-11-20"]);
    expect(periodWindow("12m", "2026-11-20", 1, null, null)).toEqual(["2025-12-01", "2026-11-20"]);
    expect(periodWindow("custom", "2026-11-20", 1, "2026-01-05", "2026-02-01")).toEqual(["2026-01-05", "2026-02-01"]);
    expect(periodWindow("custom", "2026-11-20", 1, "2026-03-01", "2026-02-01")).toEqual(["2026-11-01", "2026-11-30"]);
  });
});
