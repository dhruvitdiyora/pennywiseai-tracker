package com.pennywiseai.tracker.data.backup

import com.pennywiseai.tracker.R
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A restore while web sync waits to replace this phone's data is refused before anything is written. */
class BackupRestoreBlockTest {
    private var told = 0
    private val listener = object : BackupRestoreListener {
        var blocks = true
        override suspend fun blocksRestore() = blocks
        override suspend fun beforeRestore() {
            told++
        }
        override suspend fun afterRestore(restored: Boolean) {
            told++
        }
    }
    private val importer = BackupImporter(
        mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true),
        mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), listener,
    )
    private val bytes = backupJson.encodeToString(PennyWiseBackup.serializer(), PennyWiseBackup()).toByteArray()

    @Test
    fun aRestoreWaitsForThePendingReplace() = runBlocking {
        for (strategy in ImportStrategy.entries) {
            val result = importer.importBackupBytes(bytes, strategy)
            assertTrue(result.toString(), result is ImportResult.Error)
            assertEquals(R.string.settings_import_blocked_by_sync, (result as ImportResult.Error).userMessageRes)
        }
        assertEquals(0, told) // nothing started
    }
}
