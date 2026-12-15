/** A new one for every page, so each fades in (globals.css, .page-in). */
export default function PageTemplate({ children }: { children: React.ReactNode }) {
  return <div className="page-in">{children}</div>;
}
