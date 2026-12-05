"use client";

import { PageError } from "@/components/PageError";

export default function TransactionsError({ reset }: { reset: () => void }) {
  return <PageError title="Transactions" reset={reset} />;
}
