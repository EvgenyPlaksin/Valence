package com.lnight.valence.core.data

import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.database.AccountStateStorage
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.DeliveryKeyStorage
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.LocalKeyStore
import com.lnight.valence.core.database.RegistrationState
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.OwnInviteResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class OwnInviteRepositoryImplTest {
    @Test
    fun nicknameIsEncodedAsUtf8WithoutPlatformSpecificCharsetOverload() =
        runBlocking {
            val result = repository().getOwnInvite("Alice Smith & Co")

            assertTrue(
                (result as OwnInviteResult.Available).invite.endsWith("&n=Alice%20Smith%20%26%20Co"),
            )
        }

    @Test
    fun clearedNicknameIsOmittedFromInvite() =
        runBlocking {
            val result = repository().getOwnInvite("  ")

            assertTrue(
                (result as OwnInviteResult.Available).invite.endsWith("d=AAAAAAAAAAAAAAAAAAAAAA&g=1"),
            )
        }

    @Test
    fun nicknameIsPercentEncodedInInvite() =
        runBlocking {
            val result = repository().getOwnInvite("Alice & Bob")

            assertTrue(
                (result as OwnInviteResult.Available).invite.endsWith("&n=Alice%20%26%20Bob"),
            )
        }

    private fun repository(): OwnInviteRepositoryImpl {
        val keyStore =
            Proxy.newProxyInstance(
                LocalKeyStore::class.java.classLoader,
                arrayOf(LocalKeyStore::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "getAccountState" -> {
                        AccountStateStorage(
                            mailboxId = "mbx_test",
                            registrationState = RegistrationState.Registered,
                            nextSignedPreKeyId = 0,
                            nextOneTimePreKeyId = 0,
                            nextKyberPreKeyId = 0,
                            pendingDeliveryKey = null,
                            pendingDeliveryKeyHash = null,
                            pendingDeliveryKeyCreatedAtMillis = null,
                            nextDeliveryKeyGeneration = 2,
                        )
                    }

                    "getDeliveryKey" -> {
                        DeliveryKeyStorage(ImmutableBytes(ByteArray(16)), 0)
                    }

                    else -> {
                        throw UnsupportedOperationException(method.name)
                    }
                }
            } as LocalKeyStore
        val database =
            Proxy.newProxyInstance(
                ValenceDatabase::class.java.classLoader,
                arrayOf(ValenceDatabase::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "getKeyStore" -> keyStore
                    else -> throw UnsupportedOperationException(method.name)
                }
            } as ValenceDatabase
        val provider =
            object : ValenceDatabaseProvider {
                override suspend fun open(): DatabaseOpenResult = DatabaseOpenResult.Opened(database)

                override suspend fun close() = Unit
            }
        return OwnInviteRepositoryImpl(
            databaseProvider = provider,
            dispatchers =
                object : DispatcherProvider {
                    override val main = Dispatchers.Unconfined
                    override val io = Dispatchers.Unconfined
                    override val default = Dispatchers.Unconfined
                },
            inviteCodec = ContactInviteCodec(MailboxUuidMapper()),
        )
    }
}
