package com.lnight.valence.core.data

import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.PublicPreKey
import com.lnight.valence.core.crypto.RemotePreKeyBundle
import com.lnight.valence.core.network.http.NetworkPreKey
import com.lnight.valence.core.network.http.NetworkPreKeyBundle
import javax.inject.Inject

internal class PreKeyBundleMapper
    @Inject
    constructor() {
        fun toCrypto(bundle: NetworkPreKeyBundle): RemotePreKeyBundle =
            RemotePreKeyBundle(
                registrationId = 0,
                deviceId = 1,
                oneTimePreKey = bundle.oneTimePreKey?.toCrypto(),
                signedPreKey = bundle.signedPreKey.toCrypto(),
                identityKey = CryptoBytes(bundle.identityKey),
                kyberPreKey = bundle.kyberPreKey.toCrypto(),
            )

        private fun NetworkPreKey.toCrypto(): PublicPreKey =
            PublicPreKey(
                id = id,
                publicKey = CryptoBytes(publicKey),
                signature = signature?.let(::CryptoBytes),
            )
    }
