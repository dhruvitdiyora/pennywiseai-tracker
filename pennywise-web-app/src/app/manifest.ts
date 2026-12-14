import type { MetadataRoute } from "next";

/** The installable app (PWA): /manifest.webmanifest. Icons are the phone app's chai glass. */
export default function manifest(): MetadataRoute.Manifest {
  return {
    id: "/",
    name: "Kharcha Paani",
    short_name: "Kharcha Paani",
    description: "Track what you spend, with or without the Android app.",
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
