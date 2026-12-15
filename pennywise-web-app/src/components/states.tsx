import { StartFresh } from "./StartFresh";
import { Card, PageHeader } from "./ui";

/** Nothing on this account yet: how to begin. */
export const NoData = () => <StartFresh />;

/** Nothing matches: say so, and how to widen it. */
export function Empty({ children }: { children: React.ReactNode }) {
  return <Card className="px-6 py-8 text-center text-sm text-muted sm:py-10">{children}</Card>;
}

const Bone = ({ className }: { className: string }) => <div className={`skeleton rounded-full ${className}`} />;

/** Rows that are still loading, in the joined list they will be. */
export const LoadingRows = ({ count = 5 }: { count?: number }) => (
  <div className="rows">
    {Array.from({ length: count }, (_, i) => (
      <div key={i} className="flex min-h-18 items-center gap-3 p-3"><Bone className="size-12 shrink-0" /><div className="flex-1 space-y-2"><Bone className="h-4 w-2/5" /><Bone className="h-3 w-3/5" /></div><Bone className="h-4 w-16" /></div>
    ))}
  </div>
);

/** The placeholder a page shows while its data loads. */
export function Loading({ title, back }: { title: string; back?: { href: string; label: string; inRail?: boolean } }) {
  return (
    <div aria-busy="true" aria-live="polite">
      <PageHeader title={title} back={back} />
      <p className="sr-only">Loading…</p>
      <div aria-hidden="true" className="space-y-4">
        <Card className="space-y-3 py-6"><Bone className="h-3 w-24" /><Bone className="h-8 w-52" /><Bone className="h-3 w-36" /></Card>
        <LoadingRows />
      </div>
    </div>
  );
}

/** Home's: the cover's place, the greeting and the first cards. */
export function HomeLoading() {
  return (
    <div aria-busy="true" aria-live="polite">
      <div aria-hidden="true" className="flex items-center gap-3 pt-[calc(var(--safe-top)+1.75rem)] pb-5 pl-2"><Bone className="size-12 shrink-0" /><div className="space-y-2"><Bone className="h-5 w-32" /><Bone className="h-3 w-24" /></div></div>
      <h1 className="sr-only">Home</h1>
      <p className="sr-only">Loading…</p>
      <div aria-hidden="true" className="space-y-4"><Bone className="h-11 w-44" /><Card className="space-y-3 py-6"><Bone className="h-3 w-24" /><Bone className="h-8 w-52" /><Bone className="h-3 w-36" /></Card><LoadingRows /></div>
    </div>
  );
}
