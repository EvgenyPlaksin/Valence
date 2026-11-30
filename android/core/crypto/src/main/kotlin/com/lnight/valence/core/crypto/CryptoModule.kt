package com.lnight.valence.core.crypto

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class CryptoModule {
    @Binds
    abstract fun bindKeyStore(implementation: LibsignalKeyStore): KeyStore

    @Binds
    abstract fun bindIdentitySigner(implementation: LibsignalIdentitySigner): IdentitySigner

    @Binds
    abstract fun bindPreKeyProvider(implementation: LibsignalPreKeyProvider): PreKeyProvider

    @Binds
    abstract fun bindSessionCipher(implementation: LibsignalSessionCipher): SessionCipher

    @Binds
    abstract fun bindSealedSender(implementation: LibsignalSealedSender): SealedSender

    @Binds
    abstract fun bindSafetyNumberGenerator(implementation: LibsignalSafetyNumberGenerator): SafetyNumberGenerator

    @Binds
    abstract fun bindSenderCertificateValidator(
        implementation: LibsignalSenderCertificateValidator,
    ): SenderCertificateValidator

    @Binds
    abstract fun bindDeliveryKeyGenerator(implementation: LibsignalDeliveryKeyGenerator): DeliveryKeyGenerator

    @Binds
    abstract fun bindKeyMaterialWrapper(implementation: AndroidKeyMaterialWrapper): KeyMaterialWrapper

    @Binds
    abstract fun bindPassphraseStorage(implementation: AndroidPassphraseStorage): PassphraseStorage
}
