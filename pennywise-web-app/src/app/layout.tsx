import type { Metadata, Viewport } from "next";
import { connection } from "next/server";
import { ServiceWorker } from "@/components/ServiceWorker";
import "./globals.css";

export const metadata: Metadata = {
  title: "PennyWise",
  robots: { index: false, follow: false },
  applicationName: "PennyWise",
  // iOS: add to Home Screen opens it full screen, with the owl.
  appleWebApp: { capable: true, title: "PennyWise", statusBarStyle: "default" },
  icons: { icon: "/pwa/favicon-32.png", apple: "/pwa/apple-touch-icon.png" },
  // Next writes only the newer mobile-web-app-capable; iOS before 17.4 reads this one.
  other: { "apple-mobile-web-app-capable": "yes" },
};

export const viewport: Viewport = {
  themeColor: [
    { media: "(prefers-color-scheme: light)", color: "#e2e2e9" },
    { media: "(prefers-color-scheme: dark)", color: "#111318" },
  ],
};

export default async function RootLayout({ children }: { children: React.ReactNode }) {
  await connection(); // every page is rendered per request, so each gets its own CSP nonce
  return (
    <html lang="en">
      <body className="min-h-dvh antialiased">
        {children}
        <ServiceWorker />
      </body>
    </html>
  );
}
