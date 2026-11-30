package com.lnight.valence.core.database

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DatabaseModule {
    @Binds
    abstract fun bindValenceDatabaseProvider(implementation: ValenceDatabaseProviderImpl): ValenceDatabaseProvider
}
