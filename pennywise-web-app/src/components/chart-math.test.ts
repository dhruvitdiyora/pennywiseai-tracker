import { describe, expect, it } from "vitest";
import { ownSlices, sliceColors, smoothPath, spread } from "./chart-math";

describe("chart drawing", () => {
  it("curves through every point and never past the two it joins", () => {
    const points = [[0, 10], [10, 10], [20, 90], [30, 20], [40, 20]] as const;
    const path = smoothPath(points);
    const numbers = path.split(/[MC ]/).filter(Boolean).map(Number);
    expect(numbers.slice(0, 2)).toEqual([0, 10]);
    for (let i = 1; i < points.length; i++) {
      const seg = numbers.slice(2 + (i - 1) * 6, 2 + i * 6);
      expect(seg.slice(4)).toEqual([...points[i]!]);
      const lo = Math.min(points[i - 1]![1], points[i]![1]), hi = Math.max(points[i - 1]![1], points[i]![1]);
      for (const y of [seg[1]!, seg[3]!]) { expect(y).toBeGreaterThanOrEqual(lo); expect(y).toBeLessThanOrEqual(hi); }
    }
    expect(smoothPath([])).toBe("");
  });

  it("gives eight slices their own colours and folds a ninth into Other", () => {
    expect(new Set(sliceColors(8)).size).toBe(8);
    expect(ownSlices(9)).toBe(7);
    const nine = sliceColors(9);
    expect(nine[7]).toBe(nine[8]);
    expect(nine[6]).not.toBe(nine[7]);
  });

  it("keeps labels apart and inside", () => {
    const ys = spread([5, 6, 7, 100], 20, 10, 100);
    expect(ys).toEqual([10, 30, 50, 100]);
    expect(spread([95, 96, 97], 20, 10, 100)).toEqual([60, 80, 100]);
  });
});
