import Link from "next/link";
import { Card } from "./ui";

/** No backup imported yet. */
export function NoData() {
  return (
    <Card>
      <p className="mb-4">No data yet. Import a backup from your phone to start.</p>
      <Link href="/import" className="inline-flex min-h-11 items-center rounded-full bg-primary px-5 font-medium text-on-primary">Import a backup</Link>
    </Card>
  );
}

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
