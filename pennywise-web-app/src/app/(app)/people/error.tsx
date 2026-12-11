"use client";

import { PageError } from "@/components/PageError";

export default function PeopleError({ reset }: { reset: () => void }) {
  return <PageError title="People" reset={reset} />;
}
