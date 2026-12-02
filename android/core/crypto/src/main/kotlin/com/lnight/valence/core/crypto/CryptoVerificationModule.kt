package com.lnight.valence.core.crypto

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class CryptoVerificationModule {
    @Binds
    abstract fun bindPreKeyBundleValidator(implementation: LibsignalPreKeyBundleValidator): PreKeyBundleValidator

    @Binds
    abstract fun bindSafetyNumberFingerprintHasher(
        implementation: LibsignalSafetyNumberFingerprintHasher,
    ): SafetyNumberFingerprintHasher
}
