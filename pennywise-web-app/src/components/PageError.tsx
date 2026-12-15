"use client";

import { Icon } from "./icons";
import { Button, Card, PageHeader } from "./ui";

/** A page's error state. It never shows the error's message, which may quote data. */
export function PageError({ title, reset }: { title: string; reset: () => void }) {
  return (
    <>
      <PageHeader title={title} />
      <Card role="alert" className="flex flex-col items-center px-6 py-10 text-center">
        <span className="mb-4 grid size-16 place-items-center rounded-full bg-[color-mix(in_srgb,var(--error)_16%,transparent)] text-error"><Icon name="alert" className="size-8" /></span>
        <p className="mb-5 text-sm text-muted">This page couldn&rsquo;t be loaded. Your data is unchanged.</p>
        <Button onClick={reset}>Try again</Button>
      </Card>
    </>
  );
}
