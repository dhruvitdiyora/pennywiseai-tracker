import { readFileSync } from "node:fs";
import { beforeAll, describe, expect, it } from "vitest";
import type { Db } from "../db";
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
    expect([trendTotal.toFixed(2), v.summary.total.toFixed(2)]).toEqual(["12825.94", "12925.94"]);
    expect(v.summary.categories.length).toBeGreaterThan(0);
    expect(v.summary.merchants.length).toBeGreaterThan(0);
  });

  it("lists what unified mode leaves out for lack of a rate", async () => {
    const v = (await analyticsView(db, U, { unified: "1", cur: "INR", profile: "all" }))!;
    expect(v.leftOut).toEqual(["EUR"]);
  });

  it("works out each period's days", () => {
    expect(periodWindow("last", "2026-11-20", 15, null, null)).toEqual(["2026-10-15", "2026-11-14"]);
    expect(periodWindow("3m", "2026-11-20", 15, null, null)).toEqual(["2026-09-01", "2026-11-20"]);
    expect(periodWindow("12m", "2026-11-20", 1, null, null)).toEqual(["2025-12-01", "2026-11-20"]);
    expect(periodWindow("custom", "2026-11-20", 1, "2026-01-05", "2026-02-01")).toEqual(["2026-01-05", "2026-02-01"]);
    expect(periodWindow("custom", "2026-11-20", 1, "2026-03-01", "2026-02-01")).toEqual(["2026-11-01", "2026-11-30"]);
  });
});
