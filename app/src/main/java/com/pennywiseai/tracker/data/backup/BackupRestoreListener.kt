package com.pennywiseai.tracker.data.backup

/**
 * Told around a backup restore, so web sync can keep the restore's writes out of its outbox
 * and match the restored database with the server again afterwards.
 */
interface BackupRestoreListener {
    /** True while a restore must wait: web sync is about to replace this phone's data with the website's. */
    suspend fun blocksRestore(): Boolean = false

    suspend fun beforeRestore()

    /** [restored] is false when the restore changed nothing (it failed and rolled back). */
    suspend fun afterRestore(restored: Boolean)

    companion object {
        val NONE: BackupRestoreListener = object : BackupRestoreListener {
            override suspend fun beforeRestore() = Unit
            override suspend fun afterRestore(restored: Boolean) = Unit
        }
    }
}
