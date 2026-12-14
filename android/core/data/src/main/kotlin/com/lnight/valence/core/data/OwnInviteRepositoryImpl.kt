package com.lnight.valence.core.data

import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.OwnInviteResult
import com.lnight.valence.core.model.repository.OwnInviteRepository
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class OwnInviteRepositoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
        private val dispatchers: DispatcherProvider,
        private val inviteCodec: ContactInviteCodec,
    ) : OwnInviteRepository {
        override suspend fun getOwnInvite(nickname: String?): OwnInviteResult =
            withContext(dispatchers.io) {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.OpenFailed,
                    DatabaseOpenResult.PassphraseUnavailable,
                    -> {
                        OwnInviteResult.PersistenceFailure
                    }

                    is DatabaseOpenResult.Opened -> {
                        val database = result.database
                        val account = database.keyStore.getAccountState()
                        if (account?.registrationState !=
                            com.lnight.valence.core.database.RegistrationState.Registered
                        ) {
                            return@withContext OwnInviteResult.AccountUnavailable
                        }
                        val mailboxId = account.mailboxId ?: return@withContext OwnInviteResult.AccountUnavailable
                        val generation = account.nextDeliveryKeyGeneration - 1
                        if (generation < 1) return@withContext OwnInviteResult.AccountUnavailable
                        val storedKey =
                            database.keyStore.getDeliveryKey()
                                ?: return@withContext OwnInviteResult.DeliveryKeyUnavailable
                        val keyBytes = storedKey.keyBytes.copyBytes()
                        try {
                            if (keyBytes.size != DELIVERY_KEY_BYTES) {
                                return@withContext OwnInviteResult.DeliveryKeyUnavailable
                            }
                            val encodedKey = Base64.getUrlEncoder().withoutPadding().encodeToString(keyBytes)
                            val safeNickname =
                                nickname
                                    ?.let(inviteCodec::sanitizeDisplayName)
                                    ?.takeIf(String::isNotBlank)
                            val nicknameQuery =
                                safeNickname
                                    ?.let { name ->
                                        "&n=${URLEncoder.encode(
                                            name,
                                            StandardCharsets.UTF_8.name(),
                                        ).replace("+", "%20")}"
                                    }.orEmpty()
                            OwnInviteResult.Available(
                                "valence://invite/v1?m=$mailboxId&d=$encodedKey&g=$generation$nicknameQuery",
                            )
                        } finally {
                            keyBytes.fill(0)
                        }
                    }
                }
            }

        private companion object {
            const val DELIVERY_KEY_BYTES = 16
        }
    }
