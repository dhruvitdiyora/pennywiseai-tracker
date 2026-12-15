import { existsSync, readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { DOCK, RAIL, isCurrent } from "./nav-items";

describe("navigation", () => {
  it("keeps four tabs in the dock, and importing a backup out of it and the rail", () => {
    expect(DOCK.map((i) => i.href)).toEqual(["/", "/transactions", "/accounts", "/analytics"]);
    expect(RAIL.map((i) => i.href)).toContain("/people");
    expect([...DOCK, ...RAIL].some((i) => /import/i.test(i.href + i.label))).toBe(false);
  });

  it("still reaches the import page, from Settings and from an empty account", () => {
    expect(existsSync("src/app/(app)/import/page.tsx")).toBe(true);
    expect(readFileSync("src/app/(app)/settings/page.tsx", "utf8")).toContain('"/import"');
    expect(readFileSync("src/components/StartFresh.tsx", "utf8")).toContain('href="/import"');
  });

  it("marks a tab current on its own page and the pages under it", () => {
    expect(isCurrent("/", "/")).toBe(true);
    expect(isCurrent("/accounts", "/")).toBe(false);
    expect(isCurrent("/accounts/Bank_1", "/accounts")).toBe(true);
    expect(isCurrent("/accountsx", "/accounts")).toBe(false);
  });
});
