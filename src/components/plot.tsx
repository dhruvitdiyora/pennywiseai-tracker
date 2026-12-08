"use client";

import { useEffect, useId, useRef, useState } from "react";

/**
 * The line and bar charts, drawn in the browser so they can size to their box and answer a
 * pointer: a dashed grid with value labels on the left, date labels beneath, and the hovered
 * (or tapped) point's date and figure in a tooltip. Each is a <figure> whose drawing is hidden
 * from screen readers; a caption and a table give the same figures as text. Values come in as
 * numbers for geometry only; every label is pre-formatted (masked while amounts are hidden).
 * [axis] formats the value labels; null leaves them off (amounts hidden).
 */

/** [tick] is a shorter [label] for under the chart; the tooltip and table use [label]. */
export interface Point { label: string; value: number; text: string; tick?: string }
export interface Axis { currency: string }

function TextTable({ caption, head, rows }: { caption: string; head: [string, string]; rows: [string, string][] }) {
  return (
    // A table can't shrink to sr-only's 1px, so a clipped box holds it.
    <div className="sr-only">
      <table>
        <caption>{caption}</caption>
        <thead><tr><th scope="col">{head[0]}</th><th scope="col">{head[1]}</th></tr></thead>
        <tbody>{rows.map(([a, b], i) => <tr key={i}><th scope="row">{a}</th><td>{b}</td></tr>)}</tbody>
      </table>
    </div>
  );
}

const H = 200, TOP = 10, BOTTOM = 24, RIGHT = 8;

/**
 * The box's width, re-read when it changes; 600 until the browser has measured it. The SVG
 * is 100% wide, so it never props its box open; its drawing matches the box once measured.
 */
function useWidth() {
  const ref = useRef<HTMLDivElement>(null);
  const [width, setWidth] = useState(600);
  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    const read = () => setWidth(Math.max(200, Math.round(el.getBoundingClientRect().width)));
    read();
    const observer = new ResizeObserver(read);
    observer.observe(el);
    return () => observer.disconnect();
  }, []);
  return [ref, width] as const;
}

/** Three to five round steps covering [lo, hi]. */
export function niceTicks(lo: number, hi: number, wanted = 4): number[] {
  if (!(hi > lo)) { const pad = Math.abs(hi) * 0.1 || 1; lo -= pad; hi += pad; }
  const raw = (hi - lo) / wanted;
  const mag = 10 ** Math.floor(Math.log10(raw));
  const step = ([1, 2, 2.5, 5, 10].find((m) => m * mag >= raw) ?? 10) * mag;
  const ticks: number[] = [];
  for (let t = Math.floor(lo / step) * step; t <= hi + step * 1e-9; t += step) ticks.push(Number(t.toPrecision(12)));
  if (ticks.at(-1)! < hi) ticks.push(Number((ticks.at(-1)! + step).toPrecision(12)));
  return ticks;
}

const compact = (currency: string) => {
  try {
    return new Intl.NumberFormat("en-IN", { style: "currency", currency, notation: "compact", maximumFractionDigits: 1 });
  } catch {
    return new Intl.NumberFormat("en-IN", { notation: "compact", maximumFractionDigits: 1 });
  }
};

/** Which point labels to print under the chart: the first, the last, and evenly between as room allows. */
function labelIndexes(count: number, room: number): number[] {
  const most = Math.max(2, Math.floor(room / 96));
  if (count <= most) return Array.from({ length: count }, (_, i) => i);
  const step = (count - 1) / (most - 1);
  return [...new Set(Array.from({ length: most }, (_, i) => Math.round(i * step)))];
}

function Frame({ width, left, ticks, y, axis, points, x, children, hover, onPoint }: {
  width: number; left: number; ticks: number[]; y: (v: number) => number; axis: Axis | null; points: Point[];
  x: (i: number) => number; children: React.ReactNode; hover: number | null; onPoint: (i: number | null) => void;
}) {
  const fmt = axis ? compact(axis.currency) : null;
  const pick = (e: React.PointerEvent<SVGSVGElement>) => {
    const box = e.currentTarget.getBoundingClientRect();
    const px = ((e.clientX - box.left) / box.width) * width;
    let best = 0;
    for (let i = 1; i < points.length; i++) if (Math.abs(x(i) - px) < Math.abs(x(best) - px)) best = i;
    onPoint(best);
  };
  const tip = hover == null ? null : points[hover];
  const tipX = hover == null ? 0 : Math.min(Math.max(x(hover), 70), width - 70);
  return (
    <div className="relative">
      <svg width="100%" height={H} viewBox={`0 0 ${width} ${H}`} preserveAspectRatio="none" className="block touch-pan-y select-none" aria-hidden="true" focusable="false"
        onPointerMove={pick} onPointerDown={pick} onPointerLeave={() => onPoint(null)}>
        {ticks.map((t) => (
          <g key={t}>
            <line x1={left} x2={width - RIGHT} y1={y(t)} y2={y(t)} stroke="var(--line)" strokeDasharray={t === 0 ? undefined : "3 4"} />
            {fmt && <text x={left - 8} y={y(t)} dy="0.32em" textAnchor="end" fontSize={11} fill="var(--muted)">{fmt.format(t)}</text>}
          </g>
        ))}
        {children}
        {labelIndexes(points.length, width - left - RIGHT).map((i, k, all) => (
          <text key={i} x={x(i)} y={H - 6} fontSize={11} fill="var(--muted)"
            textAnchor={all.length > 1 && k === 0 ? "start" : k === all.length - 1 && all.length > 1 ? "end" : "middle"}>
            {points[i]!.tick ?? points[i]!.label}
          </text>
        ))}
      </svg>
      {tip && (
        <div className="glass pointer-events-none absolute top-0 z-10 -translate-x-1/2 rounded-xl px-3 py-1.5 text-xs whitespace-nowrap shadow-lg"
          style={{ left: tipX }}>
          <span className="block text-muted">{tip.label}</span>
          <span className="block font-semibold text-text">{tip.text}</span>
        </div>
      )}
    </div>
  );
}

const leftFor = (axis: Axis | null, ticks: number[]) => {
  if (!axis) return 8;
  const fmt = compact(axis.currency);
  return Math.min(80, 14 + 6.5 * Math.max(...ticks.map((t) => fmt.format(t).length)));
};

/** A line over time. [points] in order; the last point is the newest. */
export function LineChart({ title, points, color = "var(--primary)", head = ["Date", "Amount"], axis = null, note }: {
  title: string; points: Point[]; color?: string; head?: [string, string]; axis?: Axis | null; note?: string;
}) {
  const [ref, width] = useWidth();
  const [hover, setHover] = useState<number | null>(null);
  const id = useId().replace(/:/g, "");
  if (points.length === 0) return null;
  const values = points.map((p) => p.value);
  const ticks = niceTicks(Math.min(...values), Math.max(...values));
  const lo = ticks[0]!, hi = ticks.at(-1)!;
  const left = leftFor(axis, ticks);
  const inner = width - left - RIGHT;
  const x = (i: number) => (points.length === 1 ? left + inner / 2 : left + (i * inner) / (points.length - 1));
  const y = (v: number) => TOP + (H - TOP - BOTTOM) * (1 - (v - lo) / (hi - lo));
  const line = points.map((p, i) => `${x(i).toFixed(1)},${y(p.value).toFixed(1)}`).join(" ");
  const base = H - BOTTOM;
  return (
    <figure className="min-w-0">
      <div ref={ref} className="min-w-0">
        <Frame width={width} left={left} ticks={ticks} y={y} axis={axis} points={points} x={x} hover={hover} onPoint={setHover}>
          <defs>
            <linearGradient id={`fill${id}`} x1="0" x2="0" y1="0" y2="1">
              <stop offset="0%" stopColor={color} stopOpacity={0.28} />
              <stop offset="100%" stopColor={color} stopOpacity={0} />
            </linearGradient>
          </defs>
          <polygon points={`${x(0)},${base} ${line} ${x(points.length - 1)},${base}`} fill={`url(#fill${id})`} />
          <polyline points={line} fill="none" stroke={color} strokeWidth={2} strokeLinejoin="round" strokeLinecap="round" />
          {hover != null && <line x1={x(hover)} x2={x(hover)} y1={TOP} y2={base} stroke="var(--muted)" strokeDasharray="3 3" />}
          {points.length <= 31 && points.map((p, i) => i !== hover && (
            <circle key={i} cx={x(i)} cy={y(p.value)} r={3} fill={color} stroke="var(--card)" strokeWidth={1.5} />
          ))}
          {hover != null && <circle cx={x(hover)} cy={y(points[hover]!.value)} r={5} fill={color} stroke="var(--card)" strokeWidth={2} />}
        </Frame>
      </div>
      <figcaption className={note ? "mt-1 text-xs text-muted" : "sr-only"}>
        <span className="sr-only">{title}{note ? ". " : ""}</span>{note}
      </figcaption>
      <TextTable caption={title} head={head} rows={points.map((p) => [p.label, p.text])} />
    </figure>
  );
}

/** Bars, one per period, rounded at the top. */
export function BarChart({ title, points, color = "var(--expense)", head = ["Period", "Amount"], axis = null }: {
  title: string; points: Point[]; color?: string; head?: [string, string]; axis?: Axis | null;
}) {
  const [ref, width] = useWidth();
  const [hover, setHover] = useState<number | null>(null);
  if (points.length === 0) return null;
  const ticks = niceTicks(0, Math.max(...points.map((p) => p.value), 0));
  const hi = ticks.at(-1)!;
  const left = leftFor(axis, ticks);
  const inner = width - left - RIGHT;
  const step = inner / points.length;
  const bar = Math.max(1, Math.min(48, step - Math.max(2, step * 0.25)));
  const x = (i: number) => left + i * step + step / 2;
  const base = H - BOTTOM;
  const y = (v: number) => TOP + (base - TOP) * (1 - v / hi);
  return (
    <figure className="min-w-0">
      <div ref={ref} className="min-w-0">
        <Frame width={width} left={left} ticks={ticks} y={y} axis={axis} points={points} x={x} hover={hover} onPoint={setHover}>
          {hover != null && <rect x={x(hover) - step / 2} y={TOP} width={step} height={base - TOP} fill="var(--text)" opacity={0.05} />}
          {points.map((p, i) => {
            const h = Math.max(0, base - y(p.value));
            if (h <= 0) return null;
            const r = Math.min(4, bar / 2, h);
            const x0 = x(i) - bar / 2;
            return (
              <path key={i} fill={color} opacity={hover == null || hover === i ? 1 : 0.45}
                d={`M${x0},${base} V${base - h + r} Q${x0},${base - h} ${x0 + r},${base - h} H${x0 + bar - r} Q${x0 + bar},${base - h} ${x0 + bar},${base - h + r} V${base} Z`} />
            );
          })}
        </Frame>
      </div>
      <figcaption className="sr-only">{title}</figcaption>
      <TextTable caption={title} head={head} rows={points.map((p) => [p.label, p.text])} />
    </figure>
  );
}
