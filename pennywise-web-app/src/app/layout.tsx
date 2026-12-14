import type { Metadata, Viewport } from "next";
import { connection } from "next/server";
import { ServiceWorker } from "@/components/ServiceWorker";
import "./globals.css";

export const metadata: Metadata = {
  title: "Kharcha Paani",
  robots: { index: false, follow: false },
  applicationName: "Kharcha Paani",
  // iOS: add to Home Screen opens it full screen, with the chai glass. The page runs up under the
  // status bar, whose text iOS then always draws white (.status-fade, globals.css).
  appleWebApp: { capable: true, title: "Kharcha Paani", statusBarStyle: "black-translucent" },
  icons: { icon: "/pwa/favicon-32.png", apple: "/pwa/apple-touch-icon.png" },
  // Next writes only the newer mobile-web-app-capable; iOS before 17.4 reads this one.
  other: { "apple-mobile-web-app-capable": "yes" },
};

export const viewport: Viewport = {
  // The page goes edge to edge; everything that must stay clear of the notch and the home bar
  // keeps to the safe-area insets (--safe-*, globals.css), which are 0 in a browser tab.
  viewportFit: "cover",
  themeColor: [
    { media: "(prefers-color-scheme: light)", color: "#e2e2e2" },
    { media: "(prefers-color-scheme: dark)", color: "#131313" },
  ],
};

export default async function RootLayout({ children }: { children: React.ReactNode }) {
  await connection(); // every page is rendered per request, so each gets its own CSP nonce
  return (
    <html lang="en">
      <head><link rel="preload" href="/pwa/google-sans-flex.woff2" as="font" type="font/woff2" crossOrigin="anonymous" /></head>
      <body className="min-h-dvh antialiased">
        <div aria-hidden="true" className="status-fade" />
        {children}
        <ServiceWorker />
      </body>
    </html>
  );
}
