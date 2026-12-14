import { ownSlices, spread } from "./chart-math";

/**
 * The ring and the day grid, drawn on the server (the line and bar charts are in plot.tsx). Each is a <figure>: the drawing is hidden from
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

export interface Slice extends Point { color: string }

const short = (name: string, most = 14) => (name.length > most ? `${name.slice(0, most - 1).trimEnd()}…` : name);

/**
 * A ring of shares, largest first, each slice's name and share beside it on a thin line, and the
 * total in the middle (RankedDonut.kt). Past eight, the smallest are one grey "Other". The list
 * under it (drawn by the caller) has every row; so does the table.
 */
export function Donut({ title, slices, center }: { title: string; slices: Slice[]; center: { label: string; text: string } }) {
  const positive = slices.filter((s) => s.value > 0);
  const total = positive.reduce((t, s) => t + s.value, 0);
  if (total <= 0) return null;
  const own = ownSlices(positive.length);
  const rest = positive.slice(own);
  const shown = [...positive.slice(0, own), ...(rest.length ? [{ label: "Other", value: rest.reduce((t, s) => t + s.value, 0), text: "", color: rest[0]!.color }] : [])];
  const W = 360, H = 236, cx = W / 2, cy = H / 2, r = 62, thick = 17, around = 2 * Math.PI * r;
  const shares = shown.map((s) => s.value / total);
  const mids = shares.map((share, i) => (shares.slice(0, i).reduce((a, b) => a + b, 0) + share / 2) * 2 * Math.PI - Math.PI / 2);
  const gap = shown.length > 1 ? 2 : 0;
  const rows = shown.map((s, i) => ({ ...s, share: shares[i]!, mid: mids[i]!, right: Math.cos(mids[i]!) >= 0, y: cy + (r + 26) * Math.sin(mids[i]!) }));
  // Each side's names, top to bottom, kept apart; a slice too thin to name is in the list below.
  const labels = [true, false].flatMap((right) => {
    const side = rows.filter((x) => x.right === right && x.share >= 0.03).sort((a, b) => a.y - b.y);
    const ys = spread(side.map((x) => x.y), 32, 18, H - 20);
    return side.map((x, i) => ({ ...x, at: ys[i]! }));
  });
  const size = Math.min(17, (2 * (r - thick / 2) - 12) / (center.text.length * 0.6));
  return (
    <figure className="mx-auto w-full max-w-md">
      <svg viewBox={`0 0 ${W} ${H}`} className="block w-full" aria-hidden="true" focusable="false">
        {rows.map((s, i) => (
          <circle key={s.label} cx={cx} cy={cy} r={r} fill="none" style={{ stroke: s.color }} strokeWidth={thick}
            strokeDasharray={`${Math.max(0.5, shares[i]! * around - gap)} ${around}`} transform={`rotate(${((s.mid - shares[i]! * Math.PI) * 180) / Math.PI} ${cx} ${cy})`}>
            <title>{s.text ? `${s.label}: ${s.text}` : s.label}</title>
          </circle>
        ))}
        {labels.map((s) => {
          const way = s.right ? 1 : -1;
          const edge = cx + way * (r + 36);
          return (
            <g key={s.label}>
              <polyline fill="none" stroke="var(--outline)" strokeWidth={1}
                points={`${cx + (r + thick / 2 + 3) * Math.cos(s.mid)},${cy + (r + thick / 2 + 3) * Math.sin(s.mid)} ${edge - way * 12},${s.at} ${edge},${s.at}`} />
              <text x={edge + way * 5} y={s.at} textAnchor={s.right ? "start" : "end"} fontSize={11.5}>
                <tspan fill="var(--text)" fontWeight={500}>{short(s.label, 12)}</tspan>
                <tspan x={edge + way * 5} dy={14} fill="var(--muted)">{(s.share * 100).toFixed(1)}%</tspan>
              </text>
            </g>
          );
        })}
        <text x={cx} y={cy - 8} textAnchor="middle" fontSize={12} fill="var(--muted)">{center.label}</text>
        <text x={cx} y={cy + 12} textAnchor="middle" fontSize={size} fill="var(--text)" fontWeight={700}>{center.text}</text>
      </svg>
      <figcaption className="sr-only">{title}</figcaption>
      <TextTable caption={title} head={["Category", "Amount"]} rows={slices.map((s) => [s.label, s.text])} />
    </figure>
  );
}

const SHADE = [0, 38, 58, 79, 100];
const shade = (color: string, level: number) => (level === 0 ? "var(--high)" : `color-mix(in srgb, ${color} ${SHADE[level]}%, var(--card))`);
const WEEKDAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

function Legend({ color }: { color: string }) {
  return (
    <span className="flex items-center gap-1 text-xs text-muted" aria-hidden="true">
      Less{[0, 1, 2, 3, 4].map((l) => <span key={l} className="size-3 rounded-[3px]" style={{ background: shade(color, l) }} />)}More
    </span>
  );
}

type Day = Point & { date: string; weekday: number };

const month = (date: string) => new Intl.DateTimeFormat("en-GB", { month: "short", timeZone: "UTC" }).format(new Date(`${date}T00:00:00Z`));

/**
 * Home's Activity card: a column a week, Monday at the top, each day in one of four steps of amber.
 * The steps split the days that have spending into quarters, so one big day doesn't pale the rest.
 */
export function ActivityGrid({ title, days }: { title: string; days: Day[] }) {
  if (days.length === 0) return null;
  const spent = days.map((d) => d.value).filter((v) => v > 0).sort((a, b) => a - b);
  const level = (v: number) => (v <= 0 ? 0 : Math.min(4, 1 + Math.floor((spent.filter((x) => x < v).length / spent.length) * 4)));
  const fill = (l: number) => (l === 0 ? "var(--high)" : `color-mix(in srgb, var(--heat) ${[0, 38, 58, 79, 100][l]}%, var(--card))`);
  const weeks = Math.ceil((days[0]!.weekday - 1 + days.length) / 7);
  const column = (i: number) => Math.floor((days[0]!.weekday - 1 + i) / 7) + 2;
  // A month's name under the week its first day is in, unless it would touch the one before.
  const months: [number, string][] = [];
  days.forEach((d, i) => { if (d.date.endsWith("-01") && column(i) - (months.at(-1)?.[0] ?? -9) >= 3 && column(i) <= weeks) months.push([column(i), month(d.date)]); });
  return (
    <figure>
      <div aria-hidden="true" className="grid max-w-3xl gap-1" style={{ gridTemplateColumns: `1.1rem repeat(${weeks}, minmax(0, 1fr))` }}>
        {["M", "W", "F"].map((w, i) => <span key={w} className="self-center text-[11px] leading-none text-muted" style={{ gridColumn: 1, gridRow: i * 2 + 1 }}>{w}</span>)}
        {days.map((d, i) => (
          <span key={d.date} title={`${d.label}: ${d.value > 0 ? d.text : "none"}`} className="aspect-square rounded-[28%]" style={{ gridColumn: column(i), gridRow: d.weekday, background: fill(level(d.value)) }} />
        ))}
        {months.map(([c, m]) => <span key={m} className="pt-1 text-[11px] whitespace-nowrap text-muted" style={{ gridRow: 8, gridColumn: `${c} / span 3` }}>{m}</span>)}
      </div>
      <figcaption className="mt-2 flex max-w-3xl items-center justify-end gap-1 text-xs text-muted">
        <span className="sr-only">{title}</span>
        <span aria-hidden="true" className="flex items-center gap-1">Spent less{[0, 1, 2, 3, 4].map((l) => <span key={l} className="size-2.5 rounded-[3px]" style={{ background: fill(l) }} />)}Spent more</span>
      </figcaption>
      <TextTable caption={title} head={["Day", "Amount"]} rows={days.filter((d) => d.value > 0).map((d) => [d.label, d.text])} />
    </figure>
  );
}

/**
 * Days shaded by amount, darker for more. Up to 62 days is a calendar a month at a time,
 * Monday first, each day numbered; longer windows are a column per week with the months
 * above. Each day's figure shows on hover; the table gives them as text.
 */
export function Heatmap({ title, days, color = "var(--heat)" }: { title: string; days: Day[]; color?: string }) {
  if (days.length === 0) return null;
  const max = Math.max(...days.map((d) => d.value), 0);
  const level = (v: number) => (max <= 0 || v <= 0 ? 0 : Math.max(1, Math.ceil((v / max) * 4)));
  const tip = (d: Day) => `${d.label}: ${d.value > 0 ? d.text : "none"}`;
  const table = <TextTable caption={title} head={["Day", "Amount"]} rows={days.filter((d) => d.value > 0).map((d) => [d.label, d.text])} />;

  if (days.length <= 62) {
    const months = new Map<string, Day[]>();
    for (const d of days) months.set(d.date.slice(0, 7), [...(months.get(d.date.slice(0, 7)) ?? []), d]);
    return (
      <figure className="min-w-0">
        <div className="grid gap-6 sm:grid-cols-2" aria-hidden="true">
          {[...months].map(([ym, list]) => (
            <div key={ym} className="min-w-0">
              <p className="mb-2 text-sm font-semibold">{new Intl.DateTimeFormat("en-GB", { month: "long", year: "numeric", timeZone: "UTC" }).format(new Date(`${ym}-01T00:00:00Z`))}</p>
              <div className="grid grid-cols-7 gap-1 text-center text-[11px]">
                {WEEKDAYS.map((w) => <span key={w} className="pb-1 text-muted">{w.slice(0, 2)}</span>)}
                {Array.from({ length: list[0]!.weekday - 1 }, (_, i) => <span key={`b${i}`} />)}
                {list.map((d) => {
                  const l = level(d.value);
                  return (
                    <span key={d.date} title={tip(d)}
                      className={`grid aspect-square max-h-12 place-items-center rounded-[28%] text-xs font-medium ${l >= 3 ? "text-(--on-heat)" : "text-text"}`}
                      style={{ background: shade(color, l) }}>
                      {Number(d.date.slice(8))}
                    </span>
                  );
                })}
              </div>
            </div>
          ))}
        </div>
        <figcaption className="mt-3 flex flex-wrap items-center justify-between gap-2 text-xs text-muted">
          <span>Point at a day for its total.<span className="sr-only"> {title}</span></span><Legend color={color} />
        </figcaption>
        {table}
      </figure>
    );
  }

  const lead = days[0]!.weekday - 1; // Monday = 1
  const cells = [...Array.from({ length: lead }, () => null), ...days];
  const weeks = Math.ceil(cells.length / 7);
  const size = 13, gap = 3, left = 30, top = 18;
  const monthAt = new Map<number, string>();
  cells.forEach((d, i) => {
    if (d && (Number(d.date.slice(8)) === 1 || i === lead)) {
      const w = Math.floor(i / 7);
      if (![...monthAt.keys()].some((k) => w - k < 3)) monthAt.set(w, new Intl.DateTimeFormat("en-GB", { month: "short", timeZone: "UTC" }).format(new Date(`${d.date}T00:00:00Z`)));
    }
  });
  return (
    <figure className="min-w-0">
      <div className="overflow-x-auto">
        <svg width={left + weeks * (size + gap)} height={top + 7 * (size + gap)} className="block" aria-hidden="true" focusable="false">
          {[...monthAt].map(([w, m]) => <text key={w} x={left + w * (size + gap)} y={11} fontSize={11} fill="var(--muted)">{m}</text>)}
          {[0, 2, 4].map((r) => <text key={r} x={0} y={top + r * (size + gap) + size - 2} fontSize={10} fill="var(--muted)">{WEEKDAYS[r]}</text>)}
          {cells.map((d, i) => d && (
            <rect key={d.date} x={left + Math.floor(i / 7) * (size + gap)} y={top + (i % 7) * (size + gap)} width={size} height={size} rx={3}
              style={{ fill: shade(color, level(d.value)) }}>
              <title>{tip(d)}</title>
            </rect>
          ))}
        </svg>
      </div>
      <figcaption className="mt-2 flex flex-wrap items-center justify-between gap-2 text-xs text-muted">
        <span>A column a week, Monday at the top. Point at a day for its total.<span className="sr-only"> {title}</span></span><Legend color={color} />
      </figcaption>
      {table}
    </figure>
  );
}
