# Database Migrations Guide

Kharcha Paani's current Room schema lives in `app/src/main/java/com/pennywiseai/tracker/data/database/PennyWiseDatabase.kt`: `SCHEMA_VERSION`, the entities and the `@Database` `autoMigrations` list. How older files reach it lives next door in `PennyWiseMigrations.kt`: every manual migration, `ALL_MIGRATIONS` and the auto-migration specs. Start with those two when you touch the schema; this doc explains how they are organized and which rules keep upgrades safe.

## The one rule: ALL_MIGRATIONS

Manual migrations register in a single shared array in `PennyWiseMigrations.kt`:

```kotlin
val ALL_MIGRATIONS: Array<Migration> = arrayOf(
    MIGRATION_12_14,
    MIGRATION_13_14,
    // ... through MIGRATION_57_58
)
```

The Hilt provider in `di/DatabaseModule.kt` builds the app's database from that array, so registering a migration there is enough. The rule exists because of a real crash: the Hilt builder once carried its own list, missed `MIGRATION_47_48`, and v47 installs crashed on boot after updating to v48. Never pass a hand-picked list to `.addMigrations()` anywhere else.

## How a version bump ships here

### Route 1: auto-migration

Purely additive changes need no migration code. Bump `SCHEMA_VERSION`, add `AutoMigration(from = N, to = N + 1)` to the `@Database` annotation, build once so KSP exports the schema JSON, commit it. Recent examples: v55→56 created the `merchant_aliases` table and v56→57 added a nullable `account_last4` column to subscriptions.

When Room can't infer your intent, give the auto-migration a spec class in `PennyWiseMigrations.kt`:

- `Migration4To5` removes `chat_messages.sessionId` through `@DeleteColumn.Entries`
- `Migration35To36` drops the `category_budget_limits` table through `@DeleteTable.Entries`
- `Migration7To8` seeds the default categories in `onPostMigrate` (this is where the categories feature shipped)
- `Migration10To11` backfills `account_balances` from historical transaction rows
- `Migration27To28` derives `account_type` from the old `is_credit_card` flag
- `Migration43To44` inserts the Personal and Business profiles

### Route 2: manual migration

Reach for `Migration(from, to)` when data moves in ways Room can't generate: nullability flips, column guards on databases that may have drifted, backfills. `PennyWiseMigrations.kt` holds them all. Read two or three before writing your own — `MIGRATION_13_14` shows the house pattern of checking `PRAGMA table_info` before altering.

Two quirks worth knowing:

- `MIGRATION_1_2` sits in the file as a live but unregistered example. v1→2 runs as an auto-migration.
- Some manual migrations skip intermediate versions (`MIGRATION_12_14`) so devices several releases behind can jump directly.

## Room 3 plumbing

Room 3 (`androidx.room3`) has no SupportSQLite. A `Migration.migrate`, an `AutoMigrationSpec.onPostMigrate` and a `RoomDatabase.Callback.onCreate` are `suspend` and get an `androidx.sqlite.SQLiteConnection`:

- `db.execSQL(sql)` is `androidx.sqlite.execSQL`; `db.execSQL(sql, arrayOf(...))` and `db.hasColumn(table, column)` (the `PRAGMA table_info` guard) live in `data/database/RoomCompat.kt`.
- Use the connection only inside the call. Room 3 confines it, so don't hand it to a launched coroutine.
- App code calls `database.withTransaction { }` from `RoomCompat.kt`, which runs Room 3's `withWriteTransaction`. A nested call becomes a savepoint inside the outer transaction.
- Both builders set `AndroidSQLiteDriver`, the phone's own SQLite that Room 2 used. A bundled driver would put a newer SQLite under existing users' files and change the rule below. Don't switch drivers without updating it.

## Adding a migration: checklist

1. Bump `SCHEMA_VERSION` at the top of `PennyWiseDatabase.kt`. It's a top-level constant so non-Room code like `BackupExporter` can stamp backups with the same number.
2. Make your entity changes.
3. Additive change: add an `AutoMigration` entry (plus spec if ambiguous). Anything else: write the `Migration` object **and** register it in `ALL_MIGRATIONS`.
4. Build once. KSP exports `app/schemas/com.pennywiseai.tracker.data.database.PennyWiseDatabase/<version>.json` automatically (the `room.schemaLocation` arg lives in `app/build.gradle.kts`). Commit the JSON.
5. Test the upgrade against a real pre-change database if you touched existing rows.
6. Verify a fresh install still works — migrations only run on existing database files.
7. Run the update path on old Android (below). Not optional: the JVM tests can't catch it.

## Old Android runs old SQLite

Migrations run on the phone's own SQLite, not the app's. minSdk 26 (Android 8) ships SQLite 3.18, Android 13 ships 3.32.2, and only Android 14+ has 3.39+. The JVM's SQLite and our usual emulators (API 36+) are newer, so syntax that works in every test can still crash old phones. 2.22.0 shipped `HAVING` without `GROUP BY` (needs 3.39) in `MIGRATION_63_64`: every launch on Android ≤13 crashed, and Room rolled the migration back so it crashed again next launch (#922).

Avoid features newer than 3.18 in migration SQL — e.g. `HAVING` without `GROUP BY` (3.39), `RENAME COLUMN` (3.25), `DROP COLUMN` (3.35), `UPSERT` (3.24), window functions (3.25), `RETURNING` (3.35). `MigrationSqlCompatibilityTest` guards the `HAVING` case only.

**Check before merging/releasing a migration**, on the `Api26_Migration` AVD (Android 8.0, SQLite 3.18.2 — our minSdk, so the oldest SQLite we run on). `Api33_Migration` (Android 13, 3.32.2) is an optional extra.

```bash
~/Library/Android/sdk/emulator/emulator -avd Api26_Migration -port 5562 -no-snapshot-save -no-boot-anim
```

1. Quick SQL check: `adb -s emulator-5562 shell "sqlite3 :memory: '<your SQL>'"` (create the tables it touches first).
2. Real upgrade: install the last released build (`git worktree add` at its tag, `:app:assembleFdroidDebug`) with `adb -s emulator-5562 install -r <apk>`, open it once, then `adb -s emulator-5562 install -r` the new build and launch it.
3. Pass = no `FATAL` in `adb -s emulator-5562 logcat -b crash`, and this prints the new `SCHEMA_VERSION`:
   ```bash
   adb -s emulator-5562 shell "run-as com.kharchapaani.app.debug sqlite3 databases/pennywise_database 'PRAGMA user_version'"
   ```

If the AVD is missing: `sdkmanager "system-images;android-26;google_apis;arm64-v8a"` then `avdmanager create avd -n Api26_Migration -k "system-images;android-26;google_apis;arm64-v8a" -d pixel_2`.

**CI:** `.github/workflows/database-upgrade-test.yml` runs `FullUpgradeTest` (v47 → `SCHEMA_VERSION`) on an API 26 x86_64 emulator when the schemas or `data/database/` change. It uses the `standard` flavor because `fdroid` is ARM-only. It doesn't launch the app or start from a real older install, so still do the check above. To run the same test locally:

```bash
ANDROID_SERIAL=emulator-5562 ./gradlew :app:connectedStandardDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.pennywiseai.tracker.data.database.FullUpgradeTest
```

## Fork: versions above upstream

This fork's schema sits one version above upstream's: upstream is 76 here, the fork is 77.

| From | Step |
|---|---|
| 71→72, 72→73, 73→74 | upstream's, with upstream's exported 72/73/74.json |
| 74→75 | upstream's auto-migration (the `transactions.date_time` index) |
| 75→76 | upstream's `MIGRATION_75_76` (refund links, #1745), guarded column by column |
| 76→77 | the fork: `healForkUpstream75And76`, then `forkSchema` (`forkPeople`, `forkCardRewards`, `forkLoanTerms`, `forkLoanEvents`, `forkAccountOptions`, `forkSplitGroups`) and `forkSync` (web sync's `sync_ids` / `sync_outbox` / `sync_state` and the outbox triggers, `data/sync/SyncSchema.kt`); a fresh install runs `forkSync` from the create callback |

The fork's old 72 and 73 used the same numbers as upstream's for other tables, so a
database at 72 or 73 may be either. `MIGRATION_73_74` runs `healForkUpstreamSteps`
before upstream's body: it adds what a fork database lacks (reimbursement columns,
trip columns, `trip_exclusions` and its indices), each step guarded. A fork 72 arrives
there through upstream's 72→73 auto-migration; a fork 73 arrives directly. Upstream's
73→74 body then rebases manual openings with the same balance sum the fork uses, so
shown balances don't move.

The same happened again at 75 and 76 (December 2026 merge): the fork's 75 was its
schema step and its 76 web sync, upstream's 75 the `date_time` index and its 76 refund
links. So a database at 75 or 76 may be either:

- **Fork 75** (the real app): Room runs upstream's 75→76, which is guarded (`hasColumn`,
  `IF NOT EXISTS`) and so safe on it, then 76→77, whose `healForkUpstream75And76`
  adds the missing `date_time` index. The fork tables are already there; `forkSchema`
  runs again harmlessly, and `forkSync` adds web sync.
- **Fork 76** (sync test builds only): Room runs 76→77 straight away; the heal adds the
  index and upstream's refund links (its body again), and `forkSync` adds the triggers
  of tables new to sync (`refund_links`).
- **Upstream 74/75/76**: upstream's steps, then 76→77 adds the whole fork schema.

`SyncSchemaTest` checks upstream 76→77 and fork 76→77 against a fresh install (tables,
indices and all 124 triggers, byte for byte). `ForkUpgradeTest` opens upstream 71–76, fork
72, 73, 75 and 76 and a fresh install with the real migrations, checks the rows are kept
(a refund link, fork people, loan events, account options, a sync id), and compares the
result with `77.json` and its identity hash. The old fork schemas are test fixtures
only, in `app/src/test/resources/fork-schemas`. Version 77 is not frozen until a real
install takes it; at the next collision (upstream reaches 77), heal again and move the
fork step up one. The split tables (`forkSplitGroups`, people groups and bills others
paid) are part of `forkSchema` in this step. The split demo build's own 75 already has
them: it upgrades like a fork 75 and keeps their rows (`ForkUpgradeTest`, fixture
`fork-schemas/split-75.json`).

New fork tables and columns are added to the newest fork step as another
`fork…()` helper instead of a new version, for as long as no real install has
taken that version. Rules:

- Every statement in the step is idempotent: `CREATE … IF NOT EXISTS` and
  `ADD COLUMN` behind `hasColumn`. A device that already has part of the fork
  schema must be able to run the whole step again.
- Update the single exported schema JSON for the fork version instead of
  adding a new one.
- Test installs that already hold the fork version must be reinstalled after
  the step changes (Room checks the identity hash).
- At an upstream merge that brings upstream past 71, renumber the fork steps to
  sit on top of upstream (upstream + 1, + 2, …) and keep them last in
  `ALL_MIGRATIONS`; an install already on a fork version still needs a path
  from that version, so keep each guarded step runnable on its own.
- Once a real install (one we can't wipe) has taken a fork version, that
  version is frozen: later fork schema needs its own guarded step.

## No destructive fallback

Neither builder calls `fallbackToDestructiveMigration()`. A missing migration fails loudly during development instead of silently wiping a user's transaction history in production. That's deliberate; don't add one "temporarily".

## Schema files are contracts

`app/schemas/` holds one generated JSON per shipped version. Review these diffs in PRs as carefully as code: they define exactly what Room expects on disk after each hop, and every future device will migrate through them. One known gap: `48.json` was never committed (history runs 47 → 49). Nothing migrates against it, but don't treat the gap as precedent.

## Troubleshooting

**"Migration didn't properly handle"** — Room compared the migrated schema against the exported JSON and found drift. Usually a missing default value or an index your SQL forgot to create. Diff your post-migration schema against the target version's JSON.

**"Cannot find the schema file"** — confirm `exportSchema = true` on the `@Database` annotation and the `ksp { arg("room.schemaLocation", ...) }` block in `app/build.gradle.kts`.

**"Cannot add a NOT NULL column"** — add it nullable first, backfill with `UPDATE`, then rebuild the table with the constraint if you truly need it.
