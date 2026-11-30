package com.lnight.valence.core.data

import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.PassphraseStorage
import com.lnight.valence.core.database.DatabasePassphraseProvider
import com.lnight.valence.core.database.DatabasePassphraseResult
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal class CryptoDatabasePassphraseProvider
    @Inject
    constructor(
        private val storage: PassphraseStorage,
        private val dispatchers: DispatcherProvider,
    ) : DatabasePassphraseProvider {
        override suspend fun takePassphrase(): DatabasePassphraseResult =
            withContext(dispatchers.io) {
                when (val result = storage.loadOrCreate()) {
                    is CryptoResult.Success -> DatabasePassphraseResult.Available(result.value)
                    is CryptoResult.Failure -> DatabasePassphraseResult.Unavailable
                }
            }
    }
