import { StartFresh } from "./StartFresh";
import { Card } from "./ui";

/** Nothing on this account yet: how to begin. */
export const NoData = () => <StartFresh />;

/** Nothing matches: say so, and how to widen it. */
export function Empty({ children }: { children: React.ReactNode }) {
  return <Card className="text-muted">{children}</Card>;
}

/** The placeholder a page shows while its data loads. */
export function Loading({ title }: { title: string }) {
  return (
    <div aria-busy="true" aria-live="polite">
      <h1 className="mb-6 text-3xl font-bold tracking-tight sm:text-4xl">{title}</h1>
      <p className="sr-only">Loading…</p>
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-12">
        {["xl:col-span-7 h-72", "xl:col-span-5 h-72", "xl:col-span-12 h-40"].map((c) => <div key={c} className={`glass animate-pulse rounded-[28px] ${c}`} />)}
      </div>
    </div>
  );
}
