package com.lnight.valence

import android.util.Base64
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.TrustRootProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class PinnedTrustRootProvider
    @Inject
    constructor() : TrustRootProvider {
        private companion object {
            const val SERIALIZED_PUBLIC_KEY_SIZE = 33
            const val CURVE_TYPE_PREFIX = 5
        }

        override fun publicKey(): CryptoBytes {
            val encoded = BuildConfig.TRUST_ROOT_PUBLIC_KEY_BASE64
            val key =
                try {
                    Base64.decode(encoded, Base64.DEFAULT)
                } catch (failure: IllegalArgumentException) {
                    throw IllegalStateException("The pinned trust-root public key is invalid.", failure)
                }
            if (key.size != SERIALIZED_PUBLIC_KEY_SIZE || key[0] != CURVE_TYPE_PREFIX.toByte()) {
                throw IllegalStateException("The pinned trust-root public key is invalid.")
            }
            return CryptoBytes(key)
        }
    }

@Module
@InstallIn(SingletonComponent::class)
internal abstract class TrustRootModule {
    @Binds
    abstract fun bindTrustRootProvider(implementation: PinnedTrustRootProvider): TrustRootProvider
}
