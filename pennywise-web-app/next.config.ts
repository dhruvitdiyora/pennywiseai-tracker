import type { NextConfig } from "next";

const config: NextConfig = {
  output: "standalone",
  poweredByHeader: false,
  devIndicators: false, // its badge covers the navigation
  // The dev server would otherwise write AGENTS.md and CLAUDE.md into this folder.
  agentRules: false,
  serverExternalPackages: ["@electric-sql/pglite", "pg"],
  // Migrations are read from disk at boot, so the standalone build must carry them.
  outputFileTracingIncludes: { "/*": ["./drizzle/**/*"] },
  async headers() {
    return [
      {
        source: "/((?!_next/static|icons/|pwa/).*)",
        headers: [
          { key: "Cache-Control", value: "private, no-store" },
          { key: "X-Content-Type-Options", value: "nosniff" },
          { key: "Referrer-Policy", value: "no-referrer" },
          { key: "X-Frame-Options", value: "DENY" },
          { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=()" },
        ],
      },
      {
        // The app's logos, category pictures and the installed app's icons: public files, the same for everyone.
        source: "/:dir(icons|pwa)/:path*",
        headers: [
          { key: "Cache-Control", value: "public, max-age=604800" },
          { key: "X-Content-Type-Options", value: "nosniff" },
        ],
      },
    ];
  },
};
export default config;
