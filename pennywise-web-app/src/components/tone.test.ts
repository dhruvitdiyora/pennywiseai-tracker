import { describe, expect, it } from "vitest";
import { BUILTIN_COLORS } from "@/core/icon-data";
import { chipInk, contrast } from "./tone";

const rgb = (hex: string) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16)) as [number, number, number];

describe("chipInk", () => {
  it("keeps every built-in category's name readable on its own chip, in both themes", () => {
    for (const [name, color] of BUILTIN_COLORS) {
      for (const [theme, card] of [["light", 255], ["dark", 27]] as const) {
        const behind = rgb(color).map((v) => card * 0.8 + v * 0.2) as [number, number, number];
        expect(contrast(rgb(chipInk(color, theme)), behind), `${name} ${theme}`).toBeGreaterThanOrEqual(4.45);
      }
    }
  });

  it("leaves a colour that already reads alone", () => expect(chipInk("#5ac85a", "dark")).toBe("#5ac85a"));
});
