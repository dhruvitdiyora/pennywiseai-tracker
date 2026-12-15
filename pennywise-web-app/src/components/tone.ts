import type { CSSProperties } from "react";
import type { Tone } from "@/core/icons";

type Rgb = [number, number, number];
const rgb = (hex: string) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16)) as Rgb;
const hex = (c: Rgb) => `#${c.map((v) => Math.round(v).toString(16).padStart(2, "0")).join("")}`;
const mix = (a: Rgb, b: Rgb, share: number) => a.map((v, i) => v * (1 - share) + b[i]! * share) as Rgb;

/** Relative luminance. */
function luminance(c: Rgb): number {
  const [r, g, b] = c.map((v) => v / 255).map((v) => (v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4)) as Rgb;
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}
export function contrast(a: Rgb, b: Rgb): number {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x) as [number, number];
  return (hi + 0.05) / (lo + 0.05);
}

/** The card's colour and the ink of each theme (globals.css). */
const THEMES = { light: { card: rgb("#ffffff"), ink: rgb("#1b1b1b") }, dark: { card: rgb("#1b1b1b"), ink: rgb("#e2e2e2") } };

/**
 * A category's colour as text on a 20% wash of itself over a card, as the app's chips draw it
 * (TransactionItem.kt, legibleOn): moved toward the ink only as far as it needs to read at 4.5:1.
 */
export function chipInk(color: string, theme: keyof typeof THEMES): string {
  const { card, ink } = THEMES[theme];
  const own = rgb(color), behind = mix(card, own, 0.2);
  for (let share = 0; share < 1; share += 0.05) {
    const c = mix(own, ink, share);
    if (contrast(c, behind) >= 4.5) return hex(c);
  }
  return hex(ink);
}

/** IdentityAvatar's ink: white where it clears 3:1 on the fill, else black. */
const inkOn = (fill: string) => (contrast(rgb(fill), [255, 255, 255]) >= 3 ? "#ffffff" : "#000000");

const made = new Map<string, CSSProperties>();
/** The variables `.tone` (globals.css) picks from: the colour, ink on it, and it as a chip's text, in each theme. */
export function toneVars(t: Tone): CSSProperties {
  const key = `${t.light}${t.dark}`;
  let vars = made.get(key);
  if (!vars) {
    if (made.size > 500) made.clear();
    made.set(key, vars = {
      "--tl": t.light, "--td": t.dark, "--il": inkOn(t.light), "--id": inkOn(t.dark),
      "--cl": chipInk(t.light, "light"), "--cd": chipInk(t.dark, "dark"),
    } as CSSProperties);
  }
  return vars;
}
