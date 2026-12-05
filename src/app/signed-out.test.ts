import { describe, expect, it, vi } from "vitest";

// Signed out: no session, an owner exists. Nothing may reach the data.
vi.mock("next/headers", () => ({ headers: async () => new Headers(), cookies: async () => ({ get: () => undefined }) }));
vi.mock("@/server/auth", () => ({ ownerFrom: async () => null, hasOwner: async () => true }));
const NO_DATA = new Proxy({}, { get: (_, k) => { if (k === "then") return undefined; throw new Error("the database was read"); } });
vi.mock("@/server/db", () => ({ getDb: async () => NO_DATA }));

const sp = Promise.resolve({});
const redirectTarget = (e: unknown) => String((e as { digest?: string }).digest ?? e).split(";")[2];

const pages: [string, () => Promise<unknown>][] = [
  ["/ layout", async () => (await import("./(app)/layout")).default({ children: null })],
  ["/transactions", async () => (await import("./(app)/transactions/page")).default({ searchParams: sp })],
  ["/transactions/[id]", async () => (await import("./(app)/transactions/[id]/page")).default({ params: Promise.resolve({ id: "1" }) })],
  ["/", async () => (await import("./(app)/page")).default({ searchParams: sp })],
  ["/analytics", async () => (await import("./(app)/analytics/page")).default({ searchParams: sp })],
  ["/accounts", async () => (await import("./(app)/accounts/page")).default()],
  ["/accounts/[key]", async () => (await import("./(app)/accounts/[key]/page")).default({ params: Promise.resolve({ key: "A_1" }), searchParams: sp })],
];

describe("signed out", () => {
  it.each(pages)("%s redirects to sign-in", async (_, render) => {
    await expect(render()).rejects.toSatisfy((e) => redirectTarget(e) === "/sign-in");
  });

  it("the CSV export answers 401 with no rows", async () => {
    const { GET } = await import("./api/transactions.csv/route");
    const res = await GET(new Request("http://localhost/api/transactions.csv"));
    expect(res.status).toBe(401);
    expect(await res.text()).not.toContain(",");
  });
});
