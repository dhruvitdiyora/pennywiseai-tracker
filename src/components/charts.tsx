/**
 * Charts as plain SVG, drawn on the server. Each is a <figure>: the drawing is hidden from
 * screen readers, and a caption plus a table give the same figures as text. Values come in
 * as numbers for geometry only; every label is pre-formatted text (masked while amounts are
 * hidden), so no figure is computed here.
 */

export interface Point { label: string; value: number; text: string }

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

const W = 600, H = 180, PAD = 6;

/** A line over time. [points] in order; the last point is the newest. */
export function LineChart({ title, points, color = "var(--primary)", head = ["Date", "Amount"] }: {
  title: string; points: Point[]; color?: string; head?: [string, string];
}) {
  if (points.length === 0) return null;
  const values = points.map((p) => p.value);
  const min = Math.min(...values), max = Math.max(...values);
  const span = max - min || Math.abs(max) || 1;
  const x = (i: number) => (points.length === 1 ? W / 2 : PAD + (i * (W - 2 * PAD)) / (points.length - 1));
  const y = (v: number) => PAD + (H - 2 * PAD) * (1 - (v - min) / span);
  const line = points.map((p, i) => `${x(i).toFixed(1)},${y(p.value).toFixed(1)}`).join(" ");
  const zero = min < 0 && max > 0 ? y(0) : null;
  return (
    <figure className="min-w-0">
      <svg viewBox={`0 0 ${W} ${H}`} preserveAspectRatio="none" className="block h-40 w-full" aria-hidden="true" focusable="false">
        {zero != null && <line x1={0} x2={W} y1={zero} y2={zero} stroke="var(--line)" strokeDasharray="4 4" vectorEffect="non-scaling-stroke" />}
        <polygon points={`${x(0)},${H} ${line} ${x(points.length - 1)},${H}`} fill={color} opacity={0.12} />
        <polyline points={line} fill="none" stroke={color} strokeWidth={2.5} strokeLinejoin="round" strokeLinecap="round" vectorEffect="non-scaling-stroke" />
        {points.length <= 40 && points.map((p, i) => (
          <circle key={i} cx={x(i)} cy={y(p.value)} r={3} fill={color}><title>{`${p.label}: ${p.text}`}</title></circle>
        ))}
      </svg>
      <figcaption className="mt-1 flex justify-between gap-2 text-xs text-muted">
        <span>{points[0]!.label}</span><span className="sr-only">{title}</span><span>{points.at(-1)!.label}</span>
      </figcaption>
      <TextTable caption={title} head={head} rows={points.map((p) => [p.label, p.text])} />
    </figure>
  );
}

/** Bars, one per period. */
export function BarChart({ title, points, color = "var(--expense)", head = ["Period", "Amount"] }: {
  title: string; points: Point[]; color?: string; head?: [string, string];
}) {
  if (points.length === 0) return null;
  const max = Math.max(...points.map((p) => p.value), 0) || 1;
  const step = (W - 2 * PAD) / points.length;
  const bar = Math.max(1, step * 0.7);
  return (
    <figure className="min-w-0">
      <svg viewBox={`0 0 ${W} ${H}`} preserveAspectRatio="none" className="block h-40 w-full" aria-hidden="true" focusable="false">
        <line x1={0} x2={W} y1={H - 0.5} y2={H - 0.5} stroke="var(--line)" vectorEffect="non-scaling-stroke" />
        {points.map((p, i) => {
          const h = Math.max(0, (p.value / max) * (H - PAD));
          return (
            <rect key={i} x={PAD + i * step + (step - bar) / 2} y={H - h} width={bar} height={h} rx={Math.min(4, bar / 3)} fill={color}>
              <title>{`${p.label}: ${p.text}`}</title>
            </rect>
          );
        })}
      </svg>
      <figcaption className="mt-1 flex justify-between gap-2 text-xs text-muted">
        <span>{points[0]!.label}</span><span className="sr-only">{title}</span><span>{points.at(-1)!.label}</span>
      </figcaption>
      <TextTable caption={title} head={head} rows={points.map((p) => [p.label, p.text])} />
    </figure>
  );
}

export interface Slice extends Point { color: string }

/** A ring of shares. The list beside it (drawn by the caller) is its legend and text. */
export function Donut({ title, slices, center }: { title: string; slices: Slice[]; center?: string }) {
  const total = slices.reduce((t, s) => t + Math.max(0, s.value), 0);
  if (total <= 0) return null;
  const r = 15.9155; // circumference 100
  const shares = slices.map((s) => (Math.max(0, s.value) / total) * 100);
  const starts = shares.map((_, i) => shares.slice(0, i).reduce((a, b) => a + b, 0));
  return (
    <figure className="mx-auto w-44 shrink-0">
      <svg viewBox="0 0 42 42" className="block w-full" aria-hidden="true" focusable="false">
        <circle cx={21} cy={21} r={r} fill="none" stroke="var(--high)" strokeWidth={6} />
        {slices.map((s, i) => (
          <circle key={i} cx={21} cy={21} r={r} fill="none" style={{ stroke: s.color }} strokeWidth={6}
            strokeDasharray={`${shares[i]} ${100 - shares[i]!}`} strokeDashoffset={25 - starts[i]!}>
            <title>{`${s.label}: ${s.text}`}</title>
          </circle>
        ))}
        {center && <text x={21} y={22.5} textAnchor="middle" fontSize={4} fill="var(--text)" fontWeight={600}>{center}</text>}
      </svg>
      <figcaption className="sr-only">{title}</figcaption>
      <TextTable caption={title} head={["Category", "Amount"]} rows={slices.map((s) => [s.label, s.text])} />
    </figure>
  );
}

/** Days as a grid, a column per week from Monday, darker for more. */
export function Heatmap({ title, days, color = "var(--expense)" }: { title: string; days: (Point & { date: string; weekday: number })[]; color?: string }) {
  if (days.length === 0) return null;
  const max = Math.max(...days.map((d) => d.value), 0);
  const lead = days[0]!.weekday - 1; // Monday = 1
  const cells = [...Array.from({ length: lead }, () => null), ...days];
  const weeks = Math.ceil(cells.length / 7);
  const size = 12, gap = 3;
  const level = (v: number) => (max <= 0 || v <= 0 ? 0 : Math.ceil((v / max) * 4));
  return (
    <figure className="min-w-0">
      <div className="overflow-x-auto">
        <svg width={weeks * (size + gap)} height={7 * (size + gap)} className="block" aria-hidden="true" focusable="false">
          {cells.map((d, i) => d && (
            <rect key={d.date} x={Math.floor(i / 7) * (size + gap)} y={(i % 7) * (size + gap)} width={size} height={size} rx={3}
              fill={level(d.value) === 0 ? "var(--high)" : color} opacity={level(d.value) === 0 ? 1 : 0.25 + level(d.value) * 0.1875}>
              <title>{`${d.label}: ${d.text}`}</title>
            </rect>
          ))}
        </svg>
      </div>
      <figcaption className="mt-1 text-xs text-muted">Rows run Monday to Sunday; darker days had more.</figcaption>
      <TextTable caption={title} head={["Day", "Amount"]} rows={days.filter((d) => d.value > 0).map((d) => [d.label, d.text])} />
    </figure>
  );
}
