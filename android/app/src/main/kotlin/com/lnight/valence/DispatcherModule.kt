package com.lnight.valence

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.KeyMaterialWrapper
import com.lnight.valence.core.crypto.PassphraseStorage
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DispatcherModule {
    @Provides
    @Singleton
    fun provideClock(): Clock =
        object : Clock {
            override fun nowMillis(): Long = System.currentTimeMillis()
        }

    @Provides
    @Singleton
    fun provideDispatcherProvider(): DispatcherProvider =
        object : DispatcherProvider {
            override val main = Dispatchers.Main
            override val io = Dispatchers.IO
            override val default = Dispatchers.Default
        }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface ApplicationPersistenceEntryPoint {
    fun keyMaterialWrapper(): KeyMaterialWrapper

    fun passphraseStorage(): PassphraseStorage

    fun dispatcherProvider(): DispatcherProvider
}
