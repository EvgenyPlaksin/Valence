package com.lnight.valence.core.data

import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoFailure
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.PassphraseStorage
import com.lnight.valence.core.database.DatabasePassphraseResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext

class CryptoDatabasePassphraseProviderTest {
    @Test
    fun `successful storage result transfers its owned array to database opening`() =
        runBlocking {
            val passphrase = ByteArray(32) { it.toByte() }
            val provider =
                CryptoDatabasePassphraseProvider(
                    FakePassphraseStorage(CryptoResult.Success(passphrase)),
                    TestDispatchers,
                )

            val result = provider.takePassphrase()

            assertTrue(result is DatabasePassphraseResult.Available)
            val available = result as DatabasePassphraseResult.Available
            assertSame(passphrase, available.passphrase)
            assertArrayEquals(passphrase, available.passphrase)
        }

    @Test
    fun `keystore failure is represented as unavailable passphrase`() =
        runBlocking {
            val provider =
                CryptoDatabasePassphraseProvider(
                    FakePassphraseStorage(CryptoResult.Failure(CryptoFailure.MissingKeyAlias)),
                    TestDispatchers,
                )

            assertEquals(DatabasePassphraseResult.Unavailable, provider.takePassphrase())
        }

    private class FakePassphraseStorage(
        private val result: CryptoResult<ByteArray>,
    ) : PassphraseStorage {
        override fun loadOrCreate(): CryptoResult<ByteArray> = result
    }

    private object TestDispatchers : DispatcherProvider {
        override val main: CoroutineContext = Dispatchers.Unconfined
        override val io: CoroutineContext = Dispatchers.Unconfined
        override val default: CoroutineContext = Dispatchers.Unconfined
    }
}
