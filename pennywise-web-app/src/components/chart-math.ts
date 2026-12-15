type Xy = readonly [number, number];
const n = (v: number) => Number(v.toFixed(2));

/**
 * An SVG path through [points] (x increasing) that curves as the app's charts do, without ever
 * going above or below the points it joins (a monotone cubic, Fritsch and Carlson).
 */
export function smoothPath(points: readonly Xy[]): string {
  if (points.length === 0) return "";
  const [first] = points;
  let d = `M${n(first![0])} ${n(first![1])}`;
  if (points.length === 1) return d;
  const slopes = points.slice(1).map(([x, y], i) => (y - points[i]![1]) / (x - points[i]![0] || 1));
  const at = points.map((_, i) => {
    const a = slopes[i - 1], b = slopes[i];
    if (a === undefined) return b!;
    if (b === undefined) return a;
    return a * b <= 0 ? 0 : (2 * a * b) / (a + b);
  });
  for (let i = 1; i < points.length; i++) {
    const [x0, y0] = points[i - 1]!, [x1, y1] = points[i]!;
    const third = (x1 - x0) / 3;
    d += `C${n(x0 + third)} ${n(y0 + at[i - 1]! * third)} ${n(x1 - third)} ${n(y1 - at[i]! * third)} ${n(x1)} ${n(y1)}`;
  }
  return d;
}

/** At most this many slices; a longer list keeps the seven largest and folds the rest into "Other" (RankedDonutModel.kt). */
const MAX_SLICES = 8;
const LIGHT = ["#2a78d6", "#eb6834", "#1baf7a", "#eda100", "#e87ba4", "#008300", "#6250d6", "#e34948"];
const DARK = ["#3987e5", "#d95926", "#199e70", "#c98500", "#d55181", "#0ca30c", "#9085e9", "#e66767"];
const OTHER = "light-dark(#9a9893, #77766f)";

/** The app's slice colours by rank, not by category: two categories of a like colour would read as one slice. */
export function sliceColors(count: number): string[] {
  const coloured = count > MAX_SLICES ? MAX_SLICES - 1 : count;
  const order = count === 7 ? [0, 1, 2, 3, 4, 6, 5] : LIGHT.map((_, i) => i);
  return Array.from({ length: count }, (_, i) => (i < coloured ? `light-dark(${LIGHT[order[i]!]}, ${DARK[order[i]!]})` : OTHER));
}

/** Indexes of the slices drawn on their own; the rest share "Other". */
export const ownSlices = (count: number) => (count > MAX_SLICES ? MAX_SLICES - 1 : count);

/** Moves labels at [ys] (in order) apart so that each has [gap], keeping them between [lo] and [hi]. */
export function spread(ys: readonly number[], gap: number, lo: number, hi: number): number[] {
  const out = [...ys];
  for (let i = 0; i < out.length; i++) out[i] = Math.max(out[i]!, i === 0 ? lo : out[i - 1]! + gap);
  for (let i = out.length - 1; i >= 0; i--) out[i] = Math.min(out[i]!, i === out.length - 1 ? hi : out[i + 1]! - gap);
  return out;
}
