package com.lnight.valence

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoKeyAliases
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.KeyMaterialWrapper
import com.lnight.valence.core.crypto.PassphraseStorage
import com.lnight.valence.core.crypto.WrappedKeyMaterial
import com.lnight.valence.core.database.ContactKeyStorage
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.DatabasePassphraseProvider
import com.lnight.valence.core.database.DatabasePassphraseResult
import com.lnight.valence.core.database.DeliveryKeyStorage
import com.lnight.valence.core.database.IdentityKeyStorage
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.KyberPreKeyRole
import com.lnight.valence.core.database.KyberPreKeyStorage
import com.lnight.valence.core.database.OneTimePreKeyStorage
import com.lnight.valence.core.database.SignalSessionStorage
import com.lnight.valence.core.database.SignedPreKeyStorage
import com.lnight.valence.core.database.ValenceDatabaseFactory
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageId
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PersistenceRoundTripInstrumentedTest {
    @Test
    @Suppress("LongMethod")
    fun keystoreWrappedPassphraseAndCryptoRecordsSurviveDatabaseReopen() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val entryPoint =
                EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    ApplicationPersistenceEntryPoint::class.java,
                )
            val databaseName = "slice4b-${UUID.randomUUID()}.db"
            var ownedPassphrase: ByteArray? = null
            val passphraseProvider =
                object : DatabasePassphraseProvider {
                    override suspend fun takePassphrase(): DatabasePassphraseResult =
                        when (val result = entryPoint.passphraseStorage().loadOrCreate()) {
                            is CryptoResult.Success -> {
                                ownedPassphrase = result.value
                                DatabasePassphraseResult.Available(result.value)
                            }

                            is CryptoResult.Failure -> {
                                DatabasePassphraseResult.Unavailable
                            }
                        }
                }

            try {
                val wrappedIdentity = wrap(entryPoint.keyMaterialWrapper(), byteArrayOf(1, 2, 3))
                val wrappedSignedPreKey = wrap(entryPoint.keyMaterialWrapper(), byteArrayOf(4, 5, 6))
                val wrappedKyber = wrap(entryPoint.keyMaterialWrapper(), byteArrayOf(7, 8, 9))
                val wrappedOneTime = wrap(entryPoint.keyMaterialWrapper(), byteArrayOf(10, 11, 12))
                val wrappedSession = wrap(entryPoint.keyMaterialWrapper(), byteArrayOf(13, 14, 15))

                val first =
                    openDatabase(
                        context.applicationContext,
                        passphraseProvider,
                        entryPoint.dispatcherProvider(),
                        databaseName,
                    )
                first.contactStore.putContact(
                    Contact(
                        id = ContactId("contact"),
                        mailboxId = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa"),
                        displayName = "Test",
                        createdAtMillis = 1L,
                    ),
                    ContactKeyStorage(
                        contactId = "contact",
                        identityKey = ImmutableBytes(byteArrayOf(1)),
                        deliveryKey = ImmutableBytes(byteArrayOf(2)),
                        safetyNumberHash = null,
                    ),
                )
                first.keyStore.putIdentityKey(
                    IdentityKeyStorage(
                        publicKey = ImmutableBytes(byteArrayOf(20)),
                        wrappedPrivateKey = wrappedIdentity.ciphertext.toImmutableBytes(),
                        wrapIv = wrappedIdentity.iv.toImmutableBytes(),
                        keyStoreAlias = CryptoKeyAliases.MASTER_WRAPPING_KEY,
                        createdAtMillis = 1L,
                    ),
                )
                first.keyStore.putRegistrationId(41)
                first.keyStore.putSignedPreKey(
                    SignedPreKeyStorage(
                        preKeyId = 1,
                        publicKey = ImmutableBytes(byteArrayOf(21)),
                        wrappedPrivateKey = wrappedSignedPreKey.ciphertext.toImmutableBytes(),
                        wrapIv = wrappedSignedPreKey.iv.toImmutableBytes(),
                        signature = ImmutableBytes(byteArrayOf(22)),
                        createdAtMillis = 1L,
                        retiredAtMillis = null,
                    ),
                )
                first.keyStore.replaceLastResortKyberPreKey(
                    KyberPreKeyStorage(
                        preKeyId = 2,
                        publicKey = ImmutableBytes(byteArrayOf(23)),
                        wrappedPrivateKey = wrappedKyber.ciphertext.toImmutableBytes(),
                        wrapIv = wrappedKyber.iv.toImmutableBytes(),
                        signature = ImmutableBytes(byteArrayOf(24)),
                        role = KyberPreKeyRole.LastResort,
                        uploaded = false,
                        createdAtMillis = 1L,
                        retiredAtMillis = null,
                    ),
                    retiredAtMillis = 1L,
                )
                first.keyStore.putOneTimePreKeys(
                    listOf(
                        OneTimePreKeyStorage(
                            preKeyId = 3,
                            publicKey = ImmutableBytes(byteArrayOf(25)),
                            wrappedPrivateKey = wrappedOneTime.ciphertext.toImmutableBytes(),
                            wrapIv = wrappedOneTime.iv.toImmutableBytes(),
                            uploaded = false,
                        ),
                    ),
                )
                first.sessionStore.putSession(
                    SignalSessionStorage(
                        contactId = ContactId("contact"),
                        recordBlob = wrappedSession.ciphertext.toImmutableBytes(),
                        recordIv = wrappedSession.iv.toImmutableBytes(),
                        recordVersion = 1,
                        updatedAtMillis = 2L,
                    ),
                )
                first.close()
                assertTrue(requireNotNull(ownedPassphrase).all { it == 0.toByte() })

                val second =
                    openDatabase(
                        context.applicationContext,
                        passphraseProvider,
                        entryPoint.dispatcherProvider(),
                        databaseName,
                    )
                assertEquals(41, second.keyStore.getRegistrationId())
                assertArrayEquals(
                    byteArrayOf(1, 2, 3),
                    unwrap(
                        entryPoint.keyMaterialWrapper(),
                        second.keyStore.getIdentityKey()?.let {
                            WrappedKeyMaterial(
                                it.keyStoreAlias,
                                com.lnight.valence.core.crypto
                                    .CryptoBytes(it.wrappedPrivateKey.copyBytes()),
                                com.lnight.valence.core.crypto
                                    .CryptoBytes(it.wrapIv.copyBytes()),
                            )
                        },
                    ),
                )
                assertArrayEquals(
                    byteArrayOf(4, 5, 6),
                    unwrap(
                        entryPoint.keyMaterialWrapper(),
                        second.keyStore.getSignedPreKey(1)?.let {
                            WrappedKeyMaterial(
                                CryptoKeyAliases.MASTER_WRAPPING_KEY,
                                com.lnight.valence.core.crypto
                                    .CryptoBytes(it.wrappedPrivateKey.copyBytes()),
                                com.lnight.valence.core.crypto
                                    .CryptoBytes(it.wrapIv.copyBytes()),
                            )
                        },
                    ),
                )
                assertArrayEquals(
                    byteArrayOf(7, 8, 9),
                    unwrap(
                        entryPoint.keyMaterialWrapper(),
                        second.keyStore.getKyberPreKey(2)?.let {
                            WrappedKeyMaterial(
                                CryptoKeyAliases.MASTER_WRAPPING_KEY,
                                com.lnight.valence.core.crypto
                                    .CryptoBytes(it.wrappedPrivateKey.copyBytes()),
                                com.lnight.valence.core.crypto
                                    .CryptoBytes(it.wrapIv.copyBytes()),
                            )
                        },
                    ),
                )
                assertArrayEquals(
                    byteArrayOf(10, 11, 12),
                    unwrap(
                        entryPoint.keyMaterialWrapper(),
                        second.keyStore.getOneTimePreKey(3)?.let {
                            WrappedKeyMaterial(
                                CryptoKeyAliases.MASTER_WRAPPING_KEY,
                                com.lnight.valence.core.crypto
                                    .CryptoBytes(it.wrappedPrivateKey.copyBytes()),
                                com.lnight.valence.core.crypto
                                    .CryptoBytes(it.wrapIv.copyBytes()),
                            )
                        },
                    ),
                )
                assertArrayEquals(
                    byteArrayOf(13, 14, 15),
                    unwrap(
                        entryPoint.keyMaterialWrapper(),
                        second.sessionStore.getSession(ContactId("contact"))?.let {
                            WrappedKeyMaterial(
                                CryptoKeyAliases.MASTER_WRAPPING_KEY,
                                com.lnight.valence.core.crypto
                                    .CryptoBytes(it.recordBlob.copyBytes()),
                                com.lnight.valence.core.crypto
                                    .CryptoBytes(it.recordIv.copyBytes()),
                            )
                        },
                    ),
                )
                second.close()
                assertTrue(requireNotNull(ownedPassphrase).all { it == 0.toByte() })
            } finally {
                context.deleteDatabase(databaseName)
            }
        }

    private suspend fun openDatabase(
        context: android.content.Context,
        passphraseProvider: DatabasePassphraseProvider,
        dispatchers: DispatcherProvider,
        databaseName: String,
    ) = when (val result = ValenceDatabaseFactory.open(context, passphraseProvider, dispatchers, databaseName)) {
        is DatabaseOpenResult.Opened -> result.database

        is DatabaseOpenResult.OpenFailed,
        DatabaseOpenResult.PassphraseUnavailable,
        -> throw AssertionError(result)
    }

    private fun wrap(
        wrapper: KeyMaterialWrapper,
        plaintext: ByteArray,
    ): WrappedKeyMaterial =
        when (val result = wrapper.wrap(CryptoKeyAliases.MASTER_WRAPPING_KEY, plaintext)) {
            is CryptoResult.Success -> result.value
            is CryptoResult.Failure -> throw AssertionError(result.reason)
        }

    private fun unwrap(
        wrapper: KeyMaterialWrapper,
        material: WrappedKeyMaterial?,
    ): ByteArray =
        when (val result = wrapper.unwrap(requireNotNull(material))) {
            is CryptoResult.Success -> result.value
            is CryptoResult.Failure -> throw AssertionError(result.reason)
        }

    private fun com.lnight.valence.core.crypto.CryptoBytes.toImmutableBytes(): ImmutableBytes =
        ImmutableBytes(copyBytes())
}
