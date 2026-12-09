import { beforeAll, describe, expect, it } from "vitest";
import { type Dec, dec } from "@/core/decimal";
import type { Db } from "../db";
import { GOLDEN_USER as U, goldenDb, goldenFigures } from "../testing";
import { homeView } from "./home";

/** [d] at the scale the app wrote [want] with, to compare as text. */
const as = (want: string | undefined, d: Dec | null | undefined) =>
  want == null || d == null ? d?.toFixed() : d.toFixed(want.includes(".") ? want.length - want.indexOf(".") - 1 : 0);

describe("home on the golden backup", () => {
  let db: Db;
  beforeAll(async () => { db = await goldenDb(); });

  // The backup's settings: profile 1, cycle from the 15th, card spend not expense, lent and
  // borrowed in net worth, INR, native mode; made on the golden "today".
  it("follows the backup's settings and date", async () => {
    const v = (await homeView(db, U))!;
    expect(v.base.today).toBe("2026-11-20");
    expect([v.profile, v.currency, v.unified, v.range]).toEqual([1, "INR", false, "6m"]);
    expect(v.cycle).toEqual(["2026-11-15", "2026-12-14"]);
  });

  it.each([["1", "personal"], ["all", "all"]])("shows profile %s's cycle figures in one currency", async (profile, name) => {
    const want = goldenFigures(`home.${name}.cardOff`);
    for (const cur of ["INR", "JPY", "EUR"]) {
      const f = (await homeView(db, U, { profile, cur }))!.figures;
      const forgiven = dec(want[`forgiven.${cur}`] ?? "0");
      expect(as(want[`income.${cur}`], f.income), `income ${cur}`).toBe(want[`income.${cur}`]);
      expect(f.spent.eq(dec(want[`expenses.${cur}`]!).plus(forgiven)), `spent ${cur}`).toBe(true);
      expect(f.net.eq(dec(want[`net.${cur}`]!).minus(forgiven)), `net ${cur}`).toBe(true);
    }
  });

  it("converts every currency in unified mode and lists what had no rate", async () => {
    const want = goldenFigures("home.personal.cardOff");
    for (const cur of ["INR", "USD", "JPY"]) {
      const v = (await homeView(db, U, { unified: "1", cur }))!;
      expect(as(want[`spent.${cur}.total`], v.figures.spent), `spent ${cur}`).toBe(want[`spent.${cur}.total`]);
      expect(as(want[`combined.${cur}.income`], v.figures.income), `income ${cur}`).toBe(want[`combined.${cur}.income`]);
      const leftOut = Object.keys(want).filter((k) => k.startsWith(`spent.${cur}.leftOut.`)).map((k) => k.split(".").at(-1));
      for (const c of leftOut) expect(v.figures.leftOut).toContain(c);
    }
  });

  it.each([["1", "1"], ["all", "all"]])("shows profile %s's net worth per currency", async (profile, name) => {
    const want = goldenFigures(`networth.${name}.withLoans`);
    for (const cur of want.currencies!.split(",")) {
      const v = (await homeView(db, U, { profile, cur }))!;
      expect(as(want[`${cur}.net`], v.netWorth.total), `${cur} net`).toBe(want[`${cur}.net`]);
      expect(v.netWorth.others.map((t) => t.currency)).toEqual(want.currencies!.split(",").filter((c) => c !== cur));
    }
  });

  it.each([["1", "1"], ["all", "all"]])("draws profile %s's net worth trend as the app does", async (profile, name) => {
    for (const [range, key] of [["6m", "SIX_MONTHS"], ["1y", "ONE_YEAR"], ["all", "ALL"]] as const) {
      const want = goldenFigures(`networthTrend.${name}.${key}`);
      for (const cur of want.currencies!.split(",")) {
        const v = (await homeView(db, U, { profile, cur, range }))!;
        const dates = want[`${cur}.dates`]!.split(",");
        if (dates.length < 2) {
          expect(v.trend).toEqual([]);
          continue;
        }
        expect(v.trend.map((p) => p.date)).toEqual(dates);
        expect(v.trend.map((p) => as(want[`${cur}.${p.date}.net`], p.net))).toEqual(dates.map((d) => want[`${cur}.${d}.net`]));
      }
    }
  });

  it("lists counted accounts and the newest tracked transactions", async () => {
    const v = (await homeView(db, U, { profile: "1" }))!;
    expect(v.accounts.map((a) => a.key).sort()).toEqual(goldenFigures("networth.1.withLoans").accounts!.split(",").sort());
    // 43 is dated after the backup was made; recent rows are simply the newest.
    expect(v.recent.map((r) => r.id)).toEqual([43, 42, 45, 44, 41, 40, 10, 25]);
  });
});
