package com.pennywiseai.tracker.di

import com.pennywiseai.tracker.data.backup.BackupRestoreListener
import com.pennywiseai.tracker.data.sync.DataStoreSyncPreferences
import com.pennywiseai.tracker.data.sync.ExporterTakeoverBackup
import com.pennywiseai.tracker.data.sync.KeystorePhoneKeyStore
import com.pennywiseai.tracker.data.sync.PhoneKeyStore
import com.pennywiseai.tracker.data.sync.TakeoverBackup
import com.pennywiseai.tracker.data.sync.KeystoreSyncTokenStore
import com.pennywiseai.tracker.data.sync.SyncPreferences
import com.pennywiseai.tracker.data.sync.SyncTokenStore
import com.pennywiseai.tracker.data.sync.WebSyncRepository
import com.pennywiseai.tracker.data.sync.WebSyncTrigger
import com.pennywiseai.tracker.worker.WebSyncScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class WebSyncModule {
    @Binds
    abstract fun tokens(store: KeystoreSyncTokenStore): SyncTokenStore

    @Binds
    abstract fun phoneKeys(store: KeystorePhoneKeyStore): PhoneKeyStore

    @Binds
    abstract fun takeoverBackup(backup: ExporterTakeoverBackup): TakeoverBackup

    @Binds
    abstract fun preferences(preferences: DataStoreSyncPreferences): SyncPreferences

    @Binds
    abstract fun trigger(scheduler: WebSyncScheduler): WebSyncTrigger

    @Binds
    abstract fun restoreListener(repository: WebSyncRepository): BackupRestoreListener
}
