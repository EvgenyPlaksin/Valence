package com.lnight.valence.core.database

interface DatabasePassphraseProvider {
    suspend fun takePassphrase(): DatabasePassphraseResult
}

sealed interface DatabasePassphraseResult {
    data class Available(
        val passphrase: ByteArray,
    ) : DatabasePassphraseResult

    data object Unavailable : DatabasePassphraseResult
}
