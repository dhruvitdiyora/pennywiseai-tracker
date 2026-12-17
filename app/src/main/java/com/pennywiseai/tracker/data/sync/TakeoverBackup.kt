package com.pennywiseai.tracker.data.sync

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.pennywiseai.tracker.data.backup.BackupExporter
import com.pennywiseai.tracker.data.backup.ExportPrivacy
import com.pennywiseai.tracker.data.backup.ExportResult
import com.pennywiseai.tracker.data.backup.PennyWiseBackup
import com.pennywiseai.tracker.data.backup.backupJson
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.decodeFromStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Where the backup a new phone saves of its own data, before the account's replaces it, went. */
data class SavedBackup(
    /** For a person: "Download/Kharcha Paani/Kharcha_Paani_Backup_….pennywisebackup". */
    val location: String,
)

/**
 * The backup a phone saves of its own data before taking the account's (docs/sync-protocol.md,
 * "One phone"). Null when it couldn't be saved, or read back whole: then nothing is replaced.
 */
internal fun interface TakeoverBackup {
    suspend fun save(): SavedBackup?
}

/**
 * The app's own backup (the full one, receipt photos included), checked by reading it back, then
 * put where the person can find it: Download/Kharcha Paani (Android 10 and later), or the app's
 * folder in Android/data on older phones, which need no storage permission for it.
 */
@Singleton
internal class ExporterTakeoverBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val exporter: BackupExporter,
    private val database: PennyWiseDatabase,
) : TakeoverBackup {
    override suspend fun save(): SavedBackup? = try {
        // The live rows and the whole trash, hand-typed rows too: after the replace this file is all that holds them.
        val dao = database.transactionDao()
        val expected = dao.getAllTransactions().first().size + dao.getDeletedTransactions().size
        when (val r = exporter.exportBackup(ExportPrivacy.FULL, includeReceipts = true, wholeTrash = true)) {
            is ExportResult.Error -> {
                Log.w(TAG, "Backup before replacing failed")
                null
            }
            is ExportResult.Success -> try {
                if (readsBack(r.file.inputStream(), expected)) place(r.file) else null
            } finally {
                r.file.delete()
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Backup before replacing failed (${e.javaClass.simpleName})")
        null
    }

    /** The copy put out for the person, checked byte for byte against the one just read back. */
    private suspend fun place(file: File): SavedBackup? = withContext(Dispatchers.IO) {
        val digest = sha256(file.inputStream())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            val ok = runCatching {
                resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
                resolver.openInputStream(uri)!!.use { sha256(it) } == digest
            }.getOrDefault(false)
            if (!ok) {
                resolver.delete(uri, null, null)
                return@withContext null
            }
            SavedBackup("${Environment.DIRECTORY_DOWNLOADS}/$FOLDER/${file.name}")
        } else {
            val dir = File(context.getExternalFilesDir(null) ?: return@withContext null, "backups").apply { mkdirs() }
            val out = File(dir, file.name)
            file.copyTo(out, overwrite = true)
            if (sha256(out.inputStream()) != digest) {
                out.delete()
                return@withContext null
            }
            SavedBackup("Android/data/${context.packageName}/files/backups/${file.name}")
        }
    }

    private companion object {
        const val TAG = "WebSync"
        const val FOLDER = "Kharcha Paani"
    }
}

/** The file opens as a backup and holds the [expected] transactions: a restore could bring them back. */
@OptIn(ExperimentalSerializationApi::class)
internal suspend fun readsBack(input: InputStream, expected: Int): Boolean = withContext(Dispatchers.IO) {
    runCatching { input.buffered().use { backupJson.decodeFromStream<PennyWiseBackup>(it) } }
        .getOrNull()?.database?.transactions?.size == expected
}

private fun sha256(input: InputStream): String = input.use { s ->
    val md = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = s.read(buf)
        if (n < 0) break
        md.update(buf, 0, n)
    }
    md.digest().joinToString("") { "%02x".format(it) }
}
