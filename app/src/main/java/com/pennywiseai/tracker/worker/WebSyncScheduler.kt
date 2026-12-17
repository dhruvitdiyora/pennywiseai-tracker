package com.pennywiseai.tracker.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.pennywiseai.tracker.core.TransactionWidgets
import com.pennywiseai.tracker.data.database.dao.SyncDao
import com.pennywiseai.tracker.data.sync.SyncEngine
import com.pennywiseai.tracker.data.sync.SyncState
import com.pennywiseai.tracker.data.sync.WebSyncTrigger
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import com.pennywiseai.tracker.utils.canReadSms
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * When sync runs (all with a network, and only while paired): shortly after local changes
 * (one run ~30 s after the first, carrying everything since), on app open, every 6 hours,
 * and on "Sync now". A run with no local change and no pull due uses no network.
 */
@Singleton
class WebSyncScheduler @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val dao: SyncDao,
) : WebSyncTrigger {
    private val work by lazy { WorkManager.getInstance(context) }
    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    // Kept by observe(): app open enqueues nothing while not paired.
    @Volatile private var paired = false

    /** Runs for the app's life: keeps the 6-hour run while paired, and follows local changes. */
    suspend fun observe() = coroutineScope {
        launch {
            dao.observeState().map { rows -> rows.any { it.name == SyncState.STATUS && it.value == SyncState.PAIRED } }
                .distinctUntilChanged()
                .collect { isPaired ->
                    paired = isPaired
                    if (isPaired) {
                        work.enqueueUniquePeriodicWork(
                            PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
                            PeriodicWorkRequestBuilder<WebSyncWorker>(6, TimeUnit.HOURS)
                                .setConstraints(constraints)
                                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                                .setInputData(WebSyncWorker.input(SyncEngine.Reason.PERIODIC))
                                .build(),
                        )
                    } else {
                        work.cancelUniqueWork(PERIODIC)
                    }
                }
        }
        launch {
            // The triggers only fill the outbox while paired, so a waiting row means "push soon".
            dao.observePending().distinctUntilChanged().collect { pending ->
                if (pending > 0) enqueue(CHANGES, SyncEngine.Reason.CHANGES, ExistingWorkPolicy.KEEP, DEBOUNCE_SECONDS)
            }
        }
    }

    /** The app came to the front: the run pulls only when the last pull is a while ago. */
    fun onAppOpen() {
        if (paired) enqueue(APP_OPEN, SyncEngine.Reason.APP_OPEN, ExistingWorkPolicy.KEEP, 0)
    }

    override fun syncNow() = enqueue(NOW, SyncEngine.Reason.MANUAL, ExistingWorkPolicy.REPLACE, 0)

    /** True while any sync run is running. */
    override fun running(): Flow<Boolean> = work.getWorkInfosByTagFlow(TAG).map { infos -> infos.any { it.state == WorkInfo.State.RUNNING } }

    override fun cancelAll() {
        listOf(PERIODIC, CHANGES, APP_OPEN, NOW).forEach { work.cancelUniqueWork(it) }
    }

    private fun enqueue(name: String, reason: SyncEngine.Reason, policy: ExistingWorkPolicy, delaySeconds: Long) {
        work.enqueueUniqueWork(
            name, policy,
            OneTimeWorkRequestBuilder<WebSyncWorker>()
                .setConstraints(constraints)
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                .setInputData(WebSyncWorker.input(reason))
                .addTag(TAG)
                .build(),
        )
    }

    internal companion object {
        const val TAG = "pennywise_web_sync"
        const val PERIODIC = "pennywise_web_sync_periodic"
        const val CHANGES = "pennywise_web_sync_changes"
        const val APP_OPEN = "pennywise_web_sync_open"
        const val NOW = "pennywise_web_sync_now"
        const val DEBOUNCE_SECONDS = 30L
        const val BACKOFF_SECONDS = 30L
    }
}

@HiltWorker
class WebSyncWorker @AssistedInject internal constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val engine: SyncEngine,
    private val widgets: TransactionWidgets,
    private val smsScans: SmsScanManager,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val reason = runCatching { SyncEngine.Reason.valueOf(inputData.getString(KEY_REASON) ?: "") }
            .getOrDefault(SyncEngine.Reason.PERIODIC)
        val outcome = engine.run(reason)
        // Whatever this run's outcome: a replace that committed in this run or an earlier one.
        engine.followUpReplace { afterReplace() }
        return when (outcome) {
            is SyncEngine.Outcome.Retry -> if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
            else -> Result.success()
        }
    }

    /**
     * The account's data is here now (docs/sync-protocol.md, "One phone"): widgets redraw from it, and
     * the bank SMS are read again, adding only messages that no row has yet (one in the trash
     * counts), so an SMS that came in during the replace isn't lost. Not without SMS access. Run
     * through [SyncEngine.followUpReplace], so its stored mark stays until this has started.
     */
    private fun afterReplace() {
        runCatching { widgets.refresh() }
        if (applicationContext.canReadSms()) smsScans.startSmsLoggingScan(rescanAll = true)
    }

    internal companion object {
        private const val KEY_REASON = "reason"
        private const val MAX_RETRIES = 6

        fun input(reason: SyncEngine.Reason): Data = Data.Builder().putString(KEY_REASON, reason.name).build()
    }
}
