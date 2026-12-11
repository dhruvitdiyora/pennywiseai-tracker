"use client";

import { useEffect } from "react";

/** Registers /sw.js (installable app, offline page). It caches no data: see public/sw.js. */
export function ServiceWorker() {
  useEffect(() => {
    if ("serviceWorker" in navigator && window.isSecureContext) {
      navigator.serviceWorker.register("/sw.js", { scope: "/" }).catch(() => { /* the site works without it */ });
    }
  }, []);
  return null;
}
