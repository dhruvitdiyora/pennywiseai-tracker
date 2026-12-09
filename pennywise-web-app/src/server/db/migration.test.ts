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
