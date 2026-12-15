import { describe, expect, it, vi } from "vitest";

// Signed out: no session, users exist. Nothing may reach the data.
vi.mock("next/headers", () => ({ headers: async () => new Headers(), cookies: async () => ({ get: () => undefined }) }));
vi.mock("@/server/auth", () => ({ userFrom: async () => null, hasUsers: async () => true, googleEnabled: () => false }));
const NO_DATA = new Proxy({}, { get: (_, k) => { if (k === "then") return undefined; throw new Error("the database was read"); } });
vi.mock("@/server/db", () => ({ getDb: async () => NO_DATA }));

const sp = Promise.resolve({});
const redirectTarget = (e: unknown) => String((e as { digest?: string }).digest ?? e).split(";")[2];

const pages: [string, () => Promise<unknown>][] = [
  ["/ layout", async () => (await import("./(app)/layout")).default({ children: null })],
  ["/transactions", async () => (await import("./(app)/transactions/page")).default({ searchParams: sp })],
  ["/transactions/[id]", async () => (await import("./(app)/transactions/[id]/page")).default({ params: Promise.resolve({ id: "1" }) })],
  ["/", async () => (await import("./(app)/(home)/page")).default({ searchParams: sp })],
  ["/analytics", async () => (await import("./(app)/analytics/page")).default({ searchParams: sp })],
  ["/accounts", async () => (await import("./(app)/accounts/page")).default()],
  ["/accounts/[key]", async () => (await import("./(app)/accounts/[key]/page")).default({ params: Promise.resolve({ key: "A_1" }), searchParams: sp })],
  ["/import", async () => (await import("./(app)/import/page")).default()],
  ["/settings", async () => (await import("./(app)/settings/page")).default()],
  ["/transactions/new", async () => (await import("./(app)/transactions/new/page")).default()],
  ["/transactions/trash", async () => (await import("./(app)/transactions/trash/page")).default()],
  ["/settings/categories", async () => (await import("./(app)/settings/categories/page")).default()],
  ["/settings/conflicts", async () => (await import("./(app)/settings/conflicts/page")).default()],
  ["/settings/phones", async () => (await import("./(app)/settings/phones/page")).default()],
  ["/settings/sign-in", async () => (await import("./(app)/settings/sign-in/page")).default()],
  ["/people", async () => (await import("./(app)/people/page")).default({ searchParams: sp })],
  ["/people/[key]", async () => (await import("./(app)/people/[key]/page")).default({ params: Promise.resolve({ key: "1" }) })],
  ["/people/groups", async () => (await import("./(app)/people/groups/page")).default()],
  ["/people/groups/[id]", async () => (await import("./(app)/people/groups/[id]/page")).default({ params: Promise.resolve({ id: "1" }) })],
  ["/admin", async () => (await import("./(admin)/admin/page")).default()],
  ["/admin layout", async () => (await import("./(admin)/layout")).default({ children: null })],
];

const routes: [string, () => Promise<Response>][] = [
  ["make pairing code", async () => (await import("./api/sync/codes/route")).POST(new Request("http://localhost/api/sync/codes", { method: "POST", headers: { "x-pennywise": "1" } }))],
  ["unpair phone", async () => (await import("./api/sync/devices/[id]/route")).DELETE(new Request("http://localhost/x", { method: "DELETE", headers: { "x-pennywise": "1" } }), { params: Promise.resolve({ id: "d" }) })],
  ["add transaction", async () => (await import("./api/edits/transactions/route")).POST(new Request("http://localhost/x", { method: "POST", body: "{}", headers: { "x-pennywise": "1" } }))],
  ["edit transaction", async () => (await import("./api/edits/transactions/[id]/route")).PATCH(new Request("http://localhost/x", { method: "PATCH", body: "{}", headers: { "x-pennywise": "1" } }), { params: Promise.resolve({ id: "1" }) })],
  ["trash transaction", async () => (await import("./api/edits/transactions/[id]/trash/route")).POST(new Request("http://localhost/x", { method: "POST", body: "{}", headers: { "x-pennywise": "1" } }), { params: Promise.resolve({ id: "1" }) })],
  ["restore transaction", async () => (await import("./api/edits/transactions/[id]/restore/route")).POST(new Request("http://localhost/x", { method: "POST", body: "{}", headers: { "x-pennywise": "1" } }), { params: Promise.resolve({ id: "1" }) })],
  ["start from zero", async () => (await import("./api/edits/start/route")).POST(new Request("http://localhost/x", { method: "POST", body: "{}", headers: { "x-pennywise": "1" } }))],
  ["add account", async () => (await import("./api/edits/accounts/route")).POST(new Request("http://localhost/x", { method: "POST", body: "{}", headers: { "x-pennywise": "1" } }))],
  ["add category", async () => (await import("./api/edits/categories/route")).POST(new Request("http://localhost/x", { method: "POST", body: "{}", headers: { "x-pennywise": "1" } }))],
  ["edit category", async () => (await import("./api/edits/categories/[id]/route")).PATCH(new Request("http://localhost/x", { method: "PATCH", body: "{}", headers: { "x-pennywise": "1" } }), { params: Promise.resolve({ id: "1" }) })],
  ["use conflict", async () => (await import("./api/edits/conflicts/[id]/route")).POST(new Request("http://localhost/x", { method: "POST", body: "{}", headers: { "x-pennywise": "1" } }), { params: Promise.resolve({ id: "1" }) })],
  ["dismiss conflict", async () => (await import("./api/edits/conflicts/[id]/route")).DELETE(new Request("http://localhost/x", { method: "DELETE", headers: { "x-pennywise": "1" } }), { params: Promise.resolve({ id: "1" }) })],
  ["CSV export", async () => (await import("./api/transactions.csv/route")).GET(new Request("http://localhost/api/transactions.csv"))],
  ["import", async () => (await import("./api/import/route")).POST(new Request("http://localhost/api/import", { method: "POST", body: "{}", headers: { "x-pennywise": "1" } }))],
  ["delete all", async () => (await import("./api/import/route")).DELETE(new Request("http://localhost/api/import", { method: "DELETE", headers: { "x-pennywise": "1" } }))],
  ["delete own account", async () => (await import("./api/account/route")).DELETE(new Request("http://localhost/api/account", { method: "DELETE", headers: { "x-pennywise": "1" } }))],
  ["make invite", async () => (await import("./api/admin/invites/route")).POST(new Request("http://localhost/api/admin/invites", { method: "POST", body: "{}", headers: { "x-pennywise": "1" } }))],
  ["revoke invite", async () => (await import("./api/admin/invites/[id]/route")).DELETE(new Request("http://localhost/x", { method: "DELETE", headers: { "x-pennywise": "1" } }), { params: Promise.resolve({ id: "i" }) })],
  ["delete user", async () => (await import("./api/admin/users/[id]/route")).DELETE(new Request("http://localhost/x", { method: "DELETE", headers: { "x-pennywise": "1" } }), { params: Promise.resolve({ id: "u" }) })],
];

// The phone's routes take a device token, not a session: without one they answer 401 before any read.
const phoneRoutes: [string, () => Promise<Response>][] = [
  ["sync push", async () => (await import("./api/sync/push/route")).POST(new Request("http://localhost/api/sync/push", { method: "POST", body: "{}" }))],
  ["sync pull", async () => (await import("./api/sync/pull/route")).GET(new Request("http://localhost/api/sync/pull?since=0"))],
  ["sync status", async () => (await import("./api/sync/status/route")).GET(new Request("http://localhost/api/sync/status"))],
  ["sync unpair", async () => (await import("./api/sync/unpair/route")).POST(new Request("http://localhost/api/sync/unpair", { method: "POST" }))],
];

describe("signed out", () => {
  it.each(phoneRoutes)("%s answers 401 without a device token", async (_, call) => {
    const res = await call();
    expect(res.status).toBe(401);
    expect(((await res.json()) as { error: string }).error).toBe("unauthorized");
  });

  it.each(pages)("%s redirects to sign-in", async (_, render) => {
    await expect(render()).rejects.toSatisfy((e) => redirectTarget(e) === "/sign-in");
  });

  it.each(routes)("%s answers 401 with no data", async (_, call) => {
    const res = await call();
    expect(res.status).toBe(401);
    expect(await res.text()).not.toContain(",");
  });
});
