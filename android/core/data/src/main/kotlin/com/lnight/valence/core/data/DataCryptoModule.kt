package com.lnight.valence.core.data

import com.lnight.valence.core.database.DatabasePassphraseProvider
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.network.http.AuthenticatedTokenProvider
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

    @Binds
    abstract fun bindAuthRepository(implementation: AuthRepositoryImpl): AuthRepository

    @Binds
    abstract fun bindAuthenticatedTokenProvider(implementation: AuthRepositoryImpl): AuthenticatedTokenProvider
}
