import { describe, expect, it } from "vitest";
import { placeMenu } from "./place-menu";

const button = (left: number, top: number, width = 120) => ({ left, right: left + width, top, bottom: top + 44 });

describe("placeMenu", () => {
  it("never leaves the window, whichever side its button is on", () => {
    for (const width of [320, 390, 430, 768, 1024, 1440]) {
      for (const height of [480, 844]) {
        const view = { width, height };
        for (let left = 0; left + 120 <= width; left += 20) {
          for (const top of [0, 60, height / 2, height - 44]) {
            for (const menu of [{ width: 224, height: 180 }, { width: 420, height: 900 }]) {
              const p = placeMenu(button(left, top), menu, view);
              expect(p.left).toBeGreaterThanOrEqual(0);
              expect(p.left + p.width).toBeLessThanOrEqual(width);
              expect(p.top).toBeGreaterThanOrEqual(0);
              expect(p.top + Math.min(menu.height, p.maxHeight)).toBeLessThanOrEqual(height);
            }
          }
        }
      }
    }
  });

  it("lines up with its button's nearer edge when there is room, and opens upwards near the bottom", () => {
    const view = { width: 1440, height: 900 };
    expect(placeMenu(button(900, 40), { width: 240, height: 200 }, view)).toMatchObject({ left: 780, top: 92 });
    expect(placeMenu(button(300, 40), { width: 240, height: 200 }, view).left).toBe(300);
    expect(placeMenu(button(900, 840), { width: 240, height: 200 }, view).top).toBe(632);
  });
});
