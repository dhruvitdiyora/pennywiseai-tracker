package com.pennywiseai.tracker.di

import com.pennywiseai.tracker.data.sync.GoogleIdTokenSource
import com.pennywiseai.tracker.data.sync.UnavailableGoogleIdTokenSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Web sync's Google sign-in: Credential Manager on the standard flavor, none on F-Droid. */
@Module
@InstallIn(SingletonComponent::class)
abstract class WebSyncFlavorModule {
    @Binds
    abstract fun bindGoogleIdTokenSource(impl: UnavailableGoogleIdTokenSource): GoogleIdTokenSource
}
