import { describe, expect, it } from "vitest";
import { dec } from "./decimal";
import { netWorthChange } from "./home";

describe("netWorthChange", () => {
  it("rounds half up to a whole percent of what it was, owing or owning", () => {
    expect(netWorthChange(dec("194.5"), dec("100"))).toBe(95);
    expect(netWorthChange(dec("-50"), dec("-100"))).toBe(50);
    expect(netWorthChange(dec("-200"), dec("-100"))).toBe(-100);
  });
  it("has nothing to say without a figure to compare with", () => {
    expect(netWorthChange(dec("5"), undefined)).toBeNull();
    expect(netWorthChange(dec("5"), dec("0"))).toBeNull();
    expect(netWorthChange(dec("0"), dec("0"))).toBe(0);
  });
});
