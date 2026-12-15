import { readFileSync } from "node:fs";
import { PGlite } from "@electric-sql/pglite";
import { describe, expect, it } from "vitest";

// The live server holds one owner and their import, from before users had their own data.
// 0002 must hand all of it to that owner (the oldest user) and make them the admin.
const statements = (file: string) => readFileSync(`drizzle/${file}`, "utf8").split("--> statement-breakpoint").map((x) => x.trim()).filter(Boolean);
const run = async (pg: PGlite, file: string) => { for (const s of statements(file)) await pg.exec(s); };

async function before() {
  const pg = new PGlite();
  await run(pg, "0000_init.sql");
  await run(pg, "0001_loan_shares.sql");
  return pg;
}

async function seedOldData(pg: PGlite) {
  await pg.exec(`
    insert into import_info (id, imported_at, format, app_version, database_version, counts, settings)
      values (1, now(), 'PennyWise Backup v1.3', '2.0.0', 40, '{}', '{}');
    insert into transactions (source_id, transaction_hash, amount, currency, merchant_name, category, transaction_type, date_time, is_recurring, is_deleted, excluded_from_analytics)
      values (1, 'h1', '10.50', 'INR', 'Example Shop', 'Food', 'EXPENSE', '2026-11-01 10:00:00', false, false, false),
             (2, 'h2', '20', 'USD', 'Example Cafe', 'Food', 'EXPENSE', '2026-11-02 10:00:00', false, false, false);
    insert into transaction_tags (transaction_id, tag_id) values (1, 1);
    insert into merchant_aliases (merchant_name, alias) values ('Example Shop', 'Shop');
    insert into loan_shares (source_id, transaction_id, loan_id, amount) values (1, 1, 1, '5');`);
}

const one = async <T,>(pg: PGlite, q: string) => (await pg.query<T>(q)).rows;

describe("migration 0002 (several users)", () => {
  it("gives the old import to the oldest user and makes them the admin", async () => {
    const pg = await before();
    await pg.exec(`insert into "user" (id, name, email, created_at) values ('owner', 'Owner', 'owner@example.test', '2026-01-01');`);
    await seedOldData(pg);
    await run(pg, "0002_multi_user.sql");

    expect(await one(pg, `select id, role, first_user from "user"`)).toEqual([{ id: "owner", role: "admin", first_user: true }]);
    for (const t of ["import_info", "transactions", "transaction_tags", "merchant_aliases", "loan_shares"]) {
      expect(await one(pg, `select distinct user_id from ${t}`), t).toEqual([{ user_id: "owner" }]);
    }
    expect(await one(pg, `select count(*)::int as n from transactions`)).toEqual([{ n: 2 }]);
    expect(await one(pg, `select amount from transactions where source_id = 1`)).toEqual([{ amount: "10.50" }]);

    // Now a second user can hold the same phone ids, and deleting a user takes their rows.
    await pg.exec(`insert into "user" (id, name, email) values ('second', 'Second', 'second@example.test');
      insert into transactions (user_id, source_id, transaction_hash, amount, currency, merchant_name, category, transaction_type, date_time, is_recurring, is_deleted, excluded_from_analytics)
      values ('second', 1, 'x', '1', 'INR', 'M', 'C', 'EXPENSE', '2026-11-01 10:00:00', false, false, false);`);
    await expect(pg.exec(`insert into transactions (user_id, source_id, transaction_hash, amount, currency, merchant_name, category, transaction_type, date_time, is_recurring, is_deleted, excluded_from_analytics)
      values ('second', 1, 'x', '1', 'INR', 'M', 'C', 'EXPENSE', '2026-11-01 10:00:00', false, false, false)`)).rejects.toThrow();
    expect(await one(pg, `select role, first_user from "user" where id = 'second'`)).toEqual([{ role: "member", first_user: false }]);
    await pg.exec(`delete from "user" where id = 'owner'`);
    expect(await one(pg, `select user_id from transactions`)).toEqual([{ user_id: "second" }]);
    expect(await one(pg, `select count(*)::int as n from import_info`)).toEqual([{ n: 0 }]);
  });

  it("picks the oldest of several users", async () => {
    const pg = await before();
    // 0000 allowed one user; a server patched by hand might hold more.
    await pg.exec(`drop index user_single_owner;
      insert into "user" (id, name, email, created_at) values ('newer', 'N', 'n@example.test', '2026-06-01'), ('older', 'O', 'o@example.test', '2026-02-01');`);
    await seedOldData(pg);
    await pg.exec(`create unique index user_single_owner on "user" ((true)) where false;`); // so 0002's drop finds it
    await run(pg, "0002_multi_user.sql");
    expect(await one(pg, `select id, role from "user" order by id`)).toEqual([{ id: "newer", role: "member" }, { id: "older", role: "admin" }]);
    expect(await one(pg, `select distinct user_id from transactions`)).toEqual([{ user_id: "older" }]);
  });

  it("with no user, drops stray rows and leaves an empty site", async () => {
    const pg = await before();
    await seedOldData(pg);
    await run(pg, "0002_multi_user.sql");
    for (const t of ["import_info", "transactions", "transaction_tags", "merchant_aliases", "loan_shares"]) {
      expect(await one(pg, `select count(*)::int as n from ${t}`), t).toEqual([{ n: 0 }]);
    }
  });
});

// 0003 only adds the sync tables: phase 1's users, invites and data must come through untouched.
describe("migration 0003 (sync)", () => {
  it("runs on top of phase 1's data and leaves it as it was", async () => {
    const pg = await before();
    await pg.exec(`insert into "user" (id, name, email, created_at) values ('owner', 'Owner', 'owner@example.test', '2026-01-01');`);
    await seedOldData(pg);
    await run(pg, "0002_multi_user.sql");
    await pg.exec(`insert into "user" (id, name, email) values ('member', 'Member', 'member@example.test');
      insert into invite (id, token_hash, expires_at, created_by) values ('inv', 'hash', now() + interval '1 day', 'owner');
      insert into transactions (user_id, source_id, transaction_hash, amount, currency, merchant_name, category, transaction_type, date_time, is_recurring, is_deleted, excluded_from_analytics)
      values ('member', 1, 'm', '3', 'EUR', 'Example Bakery', 'Food', 'EXPENSE', '2026-11-03 10:00:00', false, false, false);`);
    const dump = async () => JSON.stringify(await Promise.all(["\"user\"", "invite", "import_info", "transactions", "transaction_tags", "merchant_aliases", "loan_shares"]
      .map((t) => one(pg, `select * from ${t} order by 1, 2`))));
    const before3 = await dump();
    await run(pg, "0003_sync.sql");
    expect(await dump()).toBe(before3);

    // The new tables work, one global rev, and deleting a user takes their sync data.
    await pg.exec(`insert into sync_devices (id, user_id, name, token_hash) values ('d1', 'member', 'Phone', 'th');
      insert into sync_pair_codes (id, user_id, code_hash, expires_at) values ('c1', 'member', 'ch', now());
      insert into sync_rows (user_id, tbl, sync_id, data, changed_at, device_id, rev)
        values ('member', 'transactions', '3b0f6d0e-6b5a-4f43-9c1e-6e2f5d7a8c41', '{"id":1}', 1, 'd1', nextval('sync_rev')),
               ('owner', 'transactions', '3b0f6d0e-6b5a-4f43-9c1e-6e2f5d7a8c41', '{"id":1}', 1, null, nextval('sync_rev'));
      insert into sync_conflicts (user_id, tbl, sync_id, data, changed_at) values ('member', 'transactions', '3b0f6d0e-6b5a-4f43-9c1e-6e2f5d7a8c41', '{}', 0);
      insert into sync_batches (device_id, batch_id, response) values ('d1', 'b1', '{}');`);
    expect(await one(pg, `select user_id, rev::int from sync_rows order by rev`)).toEqual([{ user_id: "member", rev: 1 }, { user_id: "owner", rev: 2 }]);
    await pg.exec(`delete from "user" where id = 'member'`);
    for (const t of ["sync_devices", "sync_pair_codes", "sync_conflicts", "sync_batches"]) {
      expect(await one(pg, `select count(*)::int as n from ${t}`), t).toEqual([{ n: 0 }]);
    }
    expect(await one(pg, `select user_id from sync_rows`)).toEqual([{ user_id: "owner" }]);
  });
});

describe("migration 0004 (money back)", () => {
  it("fills each stored transaction's money back from its synced row", async () => {
    const pg = await before();
    await run(pg, "0002_multi_user.sql");
    await run(pg, "0003_sync.sql");
    await pg.exec(`insert into "user" (id, name, email) values ('u', 'U', 'u@example.test');
      insert into transactions (user_id, source_id, transaction_hash, amount, currency, merchant_name, category, transaction_type, date_time, is_recurring, is_deleted, excluded_from_analytics)
      values ('u', 1, 'h1', '100', 'EUR', 'Example Shop', 'Shopping', 'EXPENSE', '2026-11-01 10:00:00', false, false, false),
             ('u', 2, 'h2', '30', 'EUR', 'Example Shop', 'Refund', 'INCOME', '2026-11-03 10:00:00', false, false, false),
             ('u', 3, 'h3', '5', 'EUR', 'Example Cafe', 'Food', 'EXPENSE', '2026-11-04 10:00:00', false, false, false);
      insert into sync_rows (user_id, tbl, sync_id, data, deleted, changed_at, rev) values
        ('u', 'transactions', gen_random_uuid(), '{"id": 1, "refundedTotal": "30.00"}', false, 0, 1),
        ('u', 'transactions', gen_random_uuid(), '{"id": 2, "refundLinkedTotal": "30.00"}', false, 0, 2),
        ('u', 'transactions', gen_random_uuid(), '{"id": 3, "refundedTotal": "not a number"}', false, 0, 3);`);
    await run(pg, "0004_money_back.sql");
    expect(await one(pg, `select source_id::int as source_id, refunded_total, refund_linked_total from transactions order by source_id`)).toEqual([
      { source_id: 1, refunded_total: "30.00", refund_linked_total: null },
      { source_id: 2, refunded_total: null, refund_linked_total: "30.00" },
      { source_id: 3, refunded_total: null, refund_linked_total: null },
    ]);
  });
});

// 0006 only adds the activity log: what is stored already comes through untouched, and it goes with its user.
describe("migration 0006 (activity log)", () => {
  it("adds an empty log beside the existing data", async () => {
    const pg = await before();
    for (const f of ["0002_multi_user.sql", "0003_sync.sql", "0004_money_back.sql", "0005_sign_in.sql"]) await run(pg, f);
    await pg.exec(`insert into "user" (id, name, email) values ('u', 'U', 'u@example.test');
      insert into sync_rows (user_id, tbl, sync_id, data, deleted, changed_at, rev) values ('u', 'transactions', gen_random_uuid(), '{"id": 1}', false, 0, 1);`);
    await run(pg, "0006_activity.sql");
    expect(await one(pg, `select count(*)::int as n from sync_rows`)).toEqual([{ n: 1 }]);
    expect(await one(pg, `select count(*)::int as n from activity_entries`)).toEqual([{ n: 0 }]);
    await pg.exec(`insert into activity_entries (user_id, kind, action, tbl) values ('u', 'change', 'changed', 'transactions')`);
    expect(await one(pg, `select info, label, from_sms from activity_entries`)).toEqual([{ info: {}, label: "", from_sms: false }]);
    await pg.exec(`delete from "user" where id = 'u'`);
    expect(await one(pg, `select count(*)::int as n from activity_entries`)).toEqual([{ n: 0 }]);
  });
});
