import { createHash } from "node:crypto";

/**
 * Which of the phone's tables sync (docs/sync-protocol.md, "Tables"). The names are the keys of
 * the backup's `database` object (BackupModels.kt, DatabaseSnapshot), plus `preferences`, one
 * row holding the settings the figures follow. A change to any other name is rejected.
 */
export const SYNC_TABLES = [
  "transactions", "categories", "cards", "account_balances", "subscriptions", "merchant_mappings",
  "merchant_aliases", "unrecognized_sms", "rules", "rule_applications", "exchange_rates", "budgets",
  "budget_categories", "transaction_splits", "loans", "transaction_groups", "trip_exclusions", "profiles",
  "people", "budget_month_snapshots", "budget_category_month_snapshots", "tags", "transaction_tag_cross_refs",
  "recurring_transactions", "goals", "goal_contributions", "loan_shares", "card_spend_goals", "reward_hints",
  "loan_events", "refund_links", "people_groups", "people_group_members", "people_group_bills", "borrowed_bills",
  "preferences",
] as const;
export type SyncTable = (typeof SYNC_TABLES)[number];

/** Left out on purpose, and why. Listed so a reader can see they weren't forgotten. */
export const NOT_SYNCED: Record<string, string> = {
  chat_messages: "The on-device AI chat: it stays on the phone, like the model that wrote it.",
  bank_notifications: "A log of the bank app notifications the phone saw; it only means something on that phone.",
  "webhook_*": "Webhook endpoints, their delivery log and settings: each phone sends its own, and they hold secrets.",
  "preferences (the rest)": "Theme, SMS scan state, developer options, language and the like are device-local.",
  receipts: "Receipt photos and PDFs are files, not rows, and can be tens of MB.",
};

const SYNCED = new Set<string>(SYNC_TABLES);
export const isSyncTable = (t: unknown): t is SyncTable => typeof t === "string" && SYNCED.has(t);

/**
 * The fields that make a row's key on the phone, where it isn't `id`. Used only to give rows
 * from an imported backup a stable sync id ([seedSyncId]).
 */
const KEY_FIELDS: Partial<Record<SyncTable, string[]>> = {
  merchant_mappings: ["merchantName"],
  merchant_aliases: ["merchantName"],
  transaction_tag_cross_refs: ["transactionId", "tagId"],
  trip_exclusions: ["groupId", "transactionHash"],
  // Split groups (phone schema 77): a member is a (group, person) pair; a bill row is keyed by its transaction.
  people_group_members: ["groupId", "personId"],
  people_group_bills: ["transactionId"],
  borrowed_bills: ["transactionId"],
};

/** The phone-side key of a row, as text ("12", "Shop", "3:7"), or null when it has none. */
export function localKey(tbl: SyncTable, row: Record<string, unknown>): string | null {
  if (tbl === "preferences") return "settings";
  const parts = (KEY_FIELDS[tbl] ?? ["id"]).map((f) => row[f]);
  if (parts.some((p) => !(typeof p === "string" || (typeof p === "number" && Number.isSafeInteger(p))))) return null;
  return parts.join(":");
}

/** The namespace for [seedSyncId] (a UUID, fixed for good: phones compute the same ids). */
export const SEED_NAMESPACE = "3b0f6d0e-6b5a-4f43-9c1e-6e2f5d7a8c41";

/** A UUID v5 (RFC 9562) of [name] in [namespace]. */
export function uuidV5(namespace: string, name: string): string {
  const ns = Buffer.from(namespace.replaceAll("-", ""), "hex");
  const h = createHash("sha1").update(ns).update(name, "utf8").digest();
  h[6] = (h[6]! & 0x0f) | 0x50;
  h[8] = (h[8]! & 0x3f) | 0x80;
  const x = h.subarray(0, 16).toString("hex");
  return `${x.slice(0, 8)}-${x.slice(8, 12)}-${x.slice(12, 16)}-${x.slice(16, 20)}-${x.slice(20)}`;
}

/**
 * The sync id of an existing row: uuidV5(SEED_NAMESPACE, "<table>:<local key>"). An import seeds
 * rows with it, and a phone's first sync gives its existing rows the same ids, so the two meet
 * instead of making copies.
 */
export const seedSyncId = (tbl: SyncTable, key: string) => uuidV5(SEED_NAMESPACE, `${tbl}:${key}`);

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
/** A sync id as stored (lower case), or null when it isn't a UUID. */
export const syncIdOf = (v: unknown) => (typeof v === "string" && UUID.test(v.toLowerCase()) ? v.toLowerCase() : null);

/** The largest row (as JSON, in bytes) a change may carry. */
export const MAX_ROW_BYTES = 64 * 1024;
const MAX_DEPTH = 16;

/**
 * A row made safe to store: strings and keys without NUL or half surrogate pairs (Postgres
 * jsonb takes neither). Null when it isn't a JSON object or nests too deep.
 */
export function cleanRow(v: unknown): Record<string, unknown> | null {
  const fix = (s: string) => s.replaceAll("\0", "").toWellFormed();
  function walk(x: unknown, depth: number): unknown {
    if (depth > MAX_DEPTH) throw new RangeError("deep");
    if (typeof x === "string") return fix(x);
    if (x === null || typeof x === "number" || typeof x === "boolean") return x;
    if (Array.isArray(x)) return x.map((y) => walk(y, depth + 1));
    if (typeof x === "object") {
      const out: Record<string, unknown> = {};
      for (const [k, y] of Object.entries(x)) out[fix(k)] = walk(y, depth + 1);
      return out;
    }
    throw new TypeError("not JSON");
  }
  if (typeof v !== "object" || v === null || Array.isArray(v)) return null;
  try {
    return walk(v, 0) as Record<string, unknown>;
  } catch {
    return null;
  }
}

export const rowBytes = (row: unknown) => Buffer.byteLength(JSON.stringify(row), "utf8");
