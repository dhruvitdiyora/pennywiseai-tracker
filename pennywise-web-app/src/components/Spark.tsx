/** A bare line with a soft fill, for the corner of a card. Decorative: the figures are beside it. */
export function Spark({ values, className = "" }: { values: number[]; className?: string }) {
  if (values.length < 2) return null;
  const lo = Math.min(...values), span = Math.max(...values) - lo || 1;
  const at = values.map((v, i) => `${((i * 100) / (values.length - 1)).toFixed(1)},${(36 - ((v - lo) / span) * 32).toFixed(1)}`).join(" ");
  return (
    <svg viewBox="0 0 100 44" preserveAspectRatio="none" className={className} aria-hidden="true" focusable="false">
      <defs><linearGradient id="spark" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stopColor="var(--primary)" stopOpacity=".28" /><stop offset="1" stopColor="var(--primary)" stopOpacity="0" /></linearGradient></defs>
      <polygon points={`0,44 ${at} 100,44`} fill="url(#spark)" />
      <polyline points={at} fill="none" stroke="var(--primary)" strokeWidth={2.5} strokeLinejoin="round" strokeLinecap="round" vectorEffect="non-scaling-stroke" />
    </svg>
  );
}
