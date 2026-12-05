"use client";

import { Button, Card, Title } from "./ui";

/** A page's error state. It never shows the error's message, which may quote data. */
export function PageError({ title, reset }: { title: string; reset: () => void }) {
  return (
    <>
      <Title>{title}</Title>
      <Card role="alert">
        <p className="mb-4">This page couldn&rsquo;t be loaded. Your data is unchanged.</p>
        <Button onClick={reset}>Try again</Button>
      </Card>
    </>
  );
}
