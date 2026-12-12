"use client";

import { useSyncExternalStore } from "react";
import { formatInstant } from "./format";

const never = () => () => {};

/** A moment the site recorded, on the viewer's clock. The server can't know that clock: until the page runs it says UTC. */
export function LocalTime({ at, dayOnly = false }: { at: string; dayOnly?: boolean }) {
  const inBrowser = useSyncExternalStore(never, () => true, () => false);
  return <time dateTime={at}>{formatInstant(at, dayOnly, inBrowser ? undefined : "UTC")}</time>;
}
