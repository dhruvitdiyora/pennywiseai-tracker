"use client";

import { PageError } from "@/components/PageError";

export default function HomeError({ reset }: { reset: () => void }) {
  return <PageError title="Something went wrong" reset={reset} />;
}
