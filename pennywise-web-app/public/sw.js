// Kharcha Paani’s service worker: it makes the site installable and shows a friendly page when
// offline. It caches the app shell only (the offline page, icons and Next's hashed static
// files). Pages and /api answers are never cached: the money stays on the server.
// Bump the version when offline.html, the icons or the font change, so installed copies fetch them again.
const CACHE = "kharcha-paani-shell-v3";
const SHELL = ["/offline.html", "/pwa/icon-192.png", "/pwa/icon-512.png", "/pwa/favicon-32.png", "/pwa/google-sans-flex.woff2"];

self.addEventListener("install", (event) => {
  event.waitUntil(caches.open(CACHE).then((c) => c.addAll(SHELL)).then(() => self.skipWaiting()));
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  );
});

/** Files that are the same for everyone and never change under their name. */
const isShell = (url) =>
  url.origin === self.location.origin && (url.pathname.startsWith("/_next/static/") || url.pathname.startsWith("/pwa/"));

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (req.mode === "navigate") {
    // Always the network; offline, the friendly page. Nothing from the answer is kept.
    event.respondWith(fetch(req).catch(() => caches.match("/offline.html")));
    return;
  }
  if (isShell(url)) {
    event.respondWith(
      caches.match(req).then((hit) => hit ?? fetch(req).then((res) => {
        if (res.ok) {
          const copy = res.clone();
          caches.open(CACHE).then((c) => c.put(req, copy));
        }
        return res;
      })),
    );
  }
  // Everything else (API calls, pages' data, CSV, images of your data) goes to the network as usual.
});
