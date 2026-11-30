package com.lnight.valence.core.data

import com.lnight.valence.core.database.DatabasePassphraseProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataCryptoModule {
    @Binds
    abstract fun bindDatabasePassphraseProvider(
        implementation: CryptoDatabasePassphraseProvider,
    ): DatabasePassphraseProvider

    @Binds
    abstract fun bindSignalStateOperationFactory(
        implementation: SignalStateOperationFactoryImpl,
    ): SignalStateOperationFactory
}
