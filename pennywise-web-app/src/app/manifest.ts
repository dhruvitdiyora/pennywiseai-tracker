import type { MetadataRoute } from "next";

/** The installable app (PWA): /manifest.webmanifest. Icons are the phone app's owl. */
export default function manifest(): MetadataRoute.Manifest {
  return {
    id: "/",
    name: "PennyWise",
    short_name: "PennyWise",
    description: "Your PennyWise money, synced from your phone.",
    start_url: "/",
    scope: "/",
    display: "standalone",
    background_color: "#e2e2e9",
    theme_color: "#e2e2e9",
    icons: [
      { src: "/pwa/icon-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
      { src: "/pwa/icon-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
      { src: "/pwa/maskable-192.png", sizes: "192x192", type: "image/png", purpose: "maskable" },
      { src: "/pwa/maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
  };
}
