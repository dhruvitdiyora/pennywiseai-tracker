package com.pennywiseai.tracker.data.database.entity

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/*
 * Web sync's own tables (docs/web-sync-plan.md, phase 3). Device-local: none of them is in
 * a backup, and the synced tables' entities don't change. Created by SyncSchema, which the
 * 75→76 migration and a fresh install both run, together with the outbox triggers.
 */

/** The sync id (a UUID shared with the server) of one local row, by its table and local key. */
@Entity(
    tableName = "sync_ids",
    primaryKeys = ["tbl", "local_key"],
    indices = [Index(value = ["sync_id"], unique = true)],
)
data class SyncIdEntity(
    /** The protocol's table name (the backup's `database` key, e.g. `rules`). */
    @ColumnInfo(name = "tbl") val tbl: String,
    /** The row's key as text: its id, or e.g. `12:3` for a tag link. */
    @ColumnInfo(name = "local_key") val localKey: String,
    @ColumnInfo(name = "sync_id") val syncId: String,
)

/** One local change waiting to go up. Written by triggers; many changes of one row are pushed once. */
@Entity(tableName = "sync_outbox", indices = [Index(value = ["tbl", "local_key"])])
data class SyncOutboxEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "seq") val seq: Long = 0,
    @ColumnInfo(name = "tbl") val tbl: String,
    @ColumnInfo(name = "local_key") val localKey: String,
    /** `upsert` or `delete`, as the trigger saw it. The pushed op follows the row as it is then. */
    @ColumnInfo(name = "op") val op: String,
    /** When the change was made, in ms since 1970 (UTC). */
    @ColumnInfo(name = "changed_at") val changedAt: Long,
)

/** Small key/value state: the trigger switch (`capture`), the pull cursor, server and status. */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "value") val value: String?,
)
