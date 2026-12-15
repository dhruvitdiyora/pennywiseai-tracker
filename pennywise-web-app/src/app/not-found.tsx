import Link from "next/link";
import { AppMark } from "@/components/AppMark";
import { Card, buttonClass } from "@/components/ui";

export const metadata = { title: "Not found · Kharcha Paani" };

/** Also what a page shows for a transaction, account or person that isn't there (any more). */
export default function NotFound() {
  return (
    <div className="flex min-h-[80dvh] flex-col items-center justify-center p-4 pt-[calc(var(--safe-top)+1rem)]">
      <Card className="flex w-full max-w-sm flex-col items-center px-6 py-8 text-center">
        <AppMark className="mb-4 size-18" />
        <h1 className="text-2xl font-bold">Nothing here</h1>
        <p className="mt-1 mb-5 text-sm text-muted">This page doesn&rsquo;t exist, or what it showed was deleted.</p>
        <Link href="/" className={buttonClass()}>Go to Home</Link>
      </Card>
    </div>
  );
}
