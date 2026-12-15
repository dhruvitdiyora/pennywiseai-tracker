import { describe, expect, it } from "vitest";
import { addVisible } from "./add-visible";

/** The answer after scrolling a page [end] px long through [ys], from the top. */
const after = (end: number, ...ys: number[]) =>
  ys.reduce((s, y) => addVisible(y, end, s.from, s.shown), addVisible(0, end, 0, true)).shown;

describe("the phone's + button", () => {
  it("shows at the top, and on a page too short to scroll", () => {
    expect(after(2000)).toBe(true);
    expect(after(0)).toBe(true);
  });
  it("hides while scrolling down and comes back on a small scroll up", () => {
    expect(after(2000, 100, 300)).toBe(false);
    expect(after(2000, 100, 300, 290)).toBe(true);
    expect(after(2000, 100, 300, 290, 320)).toBe(false);
  });
  it("shows at the end, also while the page bounces there or at the top", () => {
    expect(after(2000, 1000, 1995)).toBe(true);
    expect(after(2000, 1000, 2040, 2000)).toBe(true);
    expect(after(2000, 300, -30, 0)).toBe(true);
  });
  it("ignores jitter, but not a slow scroll", () => {
    expect(after(2000, 300, 298)).toBe(false);
    expect(after(2000, 300, 298, 296, 294)).toBe(true);
  });
});
