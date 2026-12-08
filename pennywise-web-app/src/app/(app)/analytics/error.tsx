"use client";

import { PageError } from "@/components/PageError";

export default function AnalyticsError({ reset }: { reset: () => void }) {
  return <PageError title="Analytics" reset={reset} />;
}
