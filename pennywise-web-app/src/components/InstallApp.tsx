"use client";

import { useSyncExternalStore } from "react";
import { Button, Card, IconTile } from "./ui";

type InstallEvent = Event & { prompt: () => Promise<void>; userChoice: Promise<unknown> };

// Chrome and Edge fire `beforeinstallprompt` once, early: it is kept from when this file loads.
let deferred: InstallEvent | null = null;
const listeners = new Set<() => void>();
const set = (e: InstallEvent | null) => { deferred = e; listeners.forEach((l) => l()); };
if (typeof window !== "undefined") {
  addEventListener("beforeinstallprompt", (e) => { e.preventDefault(); set(e as InstallEvent); });
  addEventListener("appinstalled", () => set(null));
}
const subscribe = (l: () => void) => { listeners.add(l); return () => { listeners.delete(l); }; };

const standalone = () => matchMedia("(display-mode: standalone)").matches || (navigator as Navigator & { standalone?: boolean }).standalone === true;
/** An iPad says it is a Mac, but a Mac has no touch. */
const isIos = () => /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);

type How = "none" | "prompt" | "ios";
const how = (): How => (standalone() ? "none" : deferred ? "prompt" : isIos() ? "ios" : "none");

/**
 * How to keep the site as an app: a button where the browser offers one (Chrome, Edge), the steps
 * on an iPhone or iPad, which has no such button, and nothing once it is installed.
 */
export function InstallApp({ className = "" }: { className?: string }) {
  const way = useSyncExternalStore(subscribe, how, () => "none" as How);
  if (way === "none") return null;
  return (
    <Card className={className}>
      <div className="mb-3 flex items-center gap-4"><IconTile icon="phone" hue="blue" /><h2 className="min-w-0 font-semibold">{way === "ios" ? "Put it on your Home Screen" : "Install as an app"}</h2></div>
      {way === "ios" ? (
        <ol className="list-decimal space-y-1.5 pl-5 text-sm">
          <li>Open this site in Safari.</li>
          <li>Tap Share, then <b>Add to Home Screen</b>.</li>
          <li>Open Kharcha Paani from its new icon. If it asks, sign in once more.</li>
        </ol>
      ) : (
        <>
          <p className="mb-4 text-sm text-muted">It opens in its own window, like any other app.</p>
          <Button onClick={() => { const e = deferred; if (e) void e.prompt().then(() => e.userChoice).then(() => set(null)); }}>Install</Button>
        </>
      )}
    </Card>
  );
}
