"use client";

import { PageError } from "@/components/PageError";

export default function AccountsError({ reset }: { reset: () => void }) {
  return <PageError title="Accounts" reset={reset} />;
}
