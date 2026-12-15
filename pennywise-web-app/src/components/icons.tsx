import { ICONAX, type IconPath } from "./icon-paths";

/** Small marks the app takes from Material: 24 × 24, round 2px strokes. The rest are its Iconax icons (icon-paths.ts). */
const LINES = {
  plus: "M12 5v14M5 12h14",
  check: "m5 12.5 4.5 4.5L19 7.5",
  close: "M6.5 6.5l11 11M17.5 6.5l-11 11",
  chevron: "M7 10l5 5 5-5",
  chevronRight: "M10 7l5 5-5 5",
  arrowUp: "M12 19V6M6.5 11.5 12 6l5.5 5.5",
  arrowDown: "M12 5v13M6.5 12.5 12 18l5.5-5.5",
  trendUp: "M4 16.5l5.5-5.5 3.5 3.5L20 7.5M14.5 7.5H20V13",
  trendDown: "M4 7.5 9.5 13 13 9.5l7 7M14.5 16.5H20V11",
  trendFlat: "M4 12h15.5M15 7.5l4.5 4.5-4.5 4.5",
  external: "M10 5H7a2.5 2.5 0 0 0-2.5 2.5v9.5A2.5 2.5 0 0 0 7 19.5h9.5a2.5 2.5 0 0 0 2.5-2.5v-3M14 4.5h5.5V10M19 5l-8 8",
} as const;
/**
 * Drawn here in the Iconax line style (24 × 24, round 1.5px strokes): the app has no undo arrow (its
 * RefreshArrow01, `undo` in icon-paths.ts, reads as "refresh"). A hook back to the left; Redo is its mirror.
 */
const THIN = {
  undoArrow: "M7.13 18.31h8c2.76 0 5-2.24 5-5s-2.24-5-5-5h-11M6.43 10.81 3.87 8.25l2.56-2.56",
  redoArrow: "M16.87 18.31h-8c-2.76 0-5-2.24-5-5s2.24-5 5-5h11M17.57 10.81l2.56-2.56-2.56-2.56",
} as const;
const SOLID = {
  more: "M5 14a2 2 0 1 0 0-4 2 2 0 0 0 0 4Zm7 0a2 2 0 1 0 0-4 2 2 0 0 0 0 4Zm7 0a2 2 0 1 0 0-4 2 2 0 0 0 0 4Z",
  up: "M7.5 14.5 12 9.5l4.5 5Z",
  down: "M7.5 9.5 12 14.5l4.5-5Z",
  phone: "M8.5 2h7A3.5 3.5 0 0 1 19 5.5v13a3.5 3.5 0 0 1-3.5 3.5h-7A3.5 3.5 0 0 1 5 18.5v-13A3.5 3.5 0 0 1 8.5 2Zm1.5 2.25a.75.75 0 0 0 0 1.5h4a.75.75 0 0 0 0-1.5ZM12 20.25a1.25 1.25 0 1 0 0-2.5 1.25 1.25 0 0 0 0 2.5Z",
} as const;

export type IconName = keyof typeof ICONAX | keyof typeof LINES | keyof typeof THIN | keyof typeof SOLID;

/** One of the app's icons, in the text's colour. Decorative: hidden from screen readers. */
export function Icon({ name, className = "" }: { name: IconName; className?: string }) {
  const art: { size?: number; paths: readonly IconPath[] } = name in LINES ? { paths: [{ d: LINES[name as keyof typeof LINES], stroke: 2 }] }
    : name in THIN ? { paths: [{ d: THIN[name as keyof typeof THIN], stroke: 1.5 }] }
    : name in SOLID ? { paths: [{ d: SOLID[name as keyof typeof SOLID] }] } : ICONAX[name as keyof typeof ICONAX];
  const size = art.size ?? 24;
  return (
    <svg viewBox={`0 0 ${size} ${size}`} fill="currentColor" className={`shrink-0 ${/\bsize-/.test(className) ? "" : "size-5"} ${className}`} aria-hidden="true" focusable="false">
      {art.paths.map((p, i) => (p.stroke
        ? <path key={i} d={p.d} fill="none" stroke="currentColor" strokeWidth={p.stroke} strokeLinecap="round" strokeLinejoin="round" opacity={p.alpha} />
        : <path key={i} d={p.d} fillRule={p.evenOdd ? "evenodd" : undefined} opacity={p.alpha} />))}
    </svg>
  );
}
