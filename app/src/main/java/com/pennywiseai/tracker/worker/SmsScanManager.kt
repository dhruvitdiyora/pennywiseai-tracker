package com.pennywiseai.tracker.worker

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.pennywiseai.tracker.core.SmsScanRunning
import com.pennywiseai.tracker.utils.canReadSms
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages SMS scanning operations using WorkManager.
 * Uses OptimizedSmsReaderWorker for parallel processing and progress tracking.
 */
@Singleton
class SmsScanManager @Inject constructor(
    @ApplicationContext private val context: Context
) : SmsScanRunning {
    private val workManager = WorkManager.getInstance(context)

    /**
     * Starts a one-time SMS scan using the optimized worker for faster processing.
     * [rescanAll] re-reads the whole scan window without deleting anything, so it
     * adds what an earlier scan missed and keeps every edit.
     */
    fun startSmsLoggingScan(rescanAll: Boolean = false) {
        val smsReaderWork = OneTimeWorkRequestBuilder<OptimizedSmsReaderWorker>()
            .setInputData(workDataOf(OptimizedSmsReaderWorker.INPUT_RESCAN_ALL to rescanAll))
            .addTag("sms_logging")
            .addTag("optimized_sms_processing")
            // Home watches this tag, so it shows a scan started here as running.
            .addTag(OptimizedSmsReaderWorker.WORK_NAME)
            .build()

        workManager.enqueueUniqueWork(
            OptimizedSmsReaderWorker.WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            smsReaderWork
        )
    }

    /**
     * An incremental scan (from the last finished one, so it reads whatever arrived while
     * messages weren't being read), unless a scan is already queued or running: that one,
     * maybe a rebuild, is never replaced.
     */
    fun startScanUnlessRunning() {
        val smsReaderWork = OneTimeWorkRequestBuilder<OptimizedSmsReaderWorker>()
            .addTag("sms_logging")
            .addTag("optimized_sms_processing")
            .addTag(OptimizedSmsReaderWorker.WORK_NAME)
            .build()
        workManager.enqueueUniqueWork(OptimizedSmsReaderWorker.WORK_NAME, ExistingWorkPolicy.KEEP, smsReaderWork)
    }

    /**
     * Stops a queued or running scan and waits until it has stopped, so it can't write among a
     * restore's rows. True if there was one; see [withScanStopped].
     */
    suspend fun stopScan(): Boolean {
        if (!isScanRunning().first()) return false
        workManager.cancelUniqueWork(OptimizedSmsReaderWorker.WORK_NAME)
        isScanRunning().first { !it }
        return true
    }

    /** [startScanUnlessRunning], for when messages may not be readable at all. */
    fun catchUpIfAllowed() {
        if (context.canReadSms()) startScanUnlessRunning()
    }

    /** Whether a scan is queued or running, whoever started it. */
    override fun isScanRunning(): Flow<Boolean> =
        workManager.getWorkInfosForUniqueWorkFlow(OptimizedSmsReaderWorker.WORK_NAME)
            .map { infos -> infos.any { !it.state.isFinished } }
}

/**
 * Runs a restore with no scan writing beside it. Scanning goes on afterwards, from the last scan
 * the backup knows, when one was stopped or the [restore]'s result [needsScan]: replacing the
 * data also drops what was read since the backup.
 */
suspend fun <T> SmsScanManager.withScanStopped(needsScan: (T) -> Boolean, restore: suspend () -> T): T {
    var scanAfter = stopScan()
    try {
        return restore().also { scanAfter = scanAfter || needsScan(it) }
    } finally {
        if (scanAfter) catchUpIfAllowed()
    }
}
