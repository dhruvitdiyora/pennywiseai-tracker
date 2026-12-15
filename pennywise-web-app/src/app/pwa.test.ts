import { existsSync, readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import manifest from "./manifest";

describe("installable app", () => {
  it("runs under the status bar and keeps clear of it with the safe-area insets", () => {
    const layout = readFileSync("src/app/layout.tsx", "utf8");
    expect(layout).toContain('statusBarStyle: "black-translucent"');
    expect(layout).toContain('viewportFit: "cover"');
    const css = readFileSync("src/app/globals.css", "utf8");
    for (const side of ["top", "right", "bottom", "left"]) expect(css).toContain(`env(safe-area-inset-${side}, 0px)`);
    expect(readFileSync("public/offline.html", "utf8")).toContain("viewport-fit=cover");
  });

  it("has a standalone manifest whose icons exist", () => {
    const m = manifest();
    expect(m).toMatchObject({ name: "Kharcha Paani", display: "standalone", start_url: "/" });
    for (const icon of m.icons ?? []) expect(existsSync(`public${icon.src}`), icon.src).toBe(true);
    expect(m.icons?.some((i) => i.purpose === "maskable" && i.sizes === "512x512")).toBe(true);
  });

  it("caches only the shell: no API answers, no pages", () => {
    const sw = readFileSync("public/sw.js", "utf8");
    const shell = JSON.parse(/const SHELL = (\[[^\]]*\])/.exec(sw)![1]!) as string[];
    for (const f of shell) {
      expect(existsSync(`public${f}`), f).toBe(true);
      expect(f.startsWith("/api")).toBe(false);
    }
    // Only static files are ever put in the cache; navigations go to the network.
    expect(sw.match(/\.put\(/g)?.length).toBe(1);
    expect(sw).toContain('url.pathname.startsWith("/_next/static/") || url.pathname.startsWith("/pwa/")');
  });
});
