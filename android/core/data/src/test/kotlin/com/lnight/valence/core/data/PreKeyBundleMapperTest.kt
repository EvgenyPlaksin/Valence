package com.lnight.valence.core.data

import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.network.http.NetworkPreKey
import com.lnight.valence.core.network.http.NetworkPreKeyBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreKeyBundleMapperTest {
    @Test
    fun `maps version one response to fixed device and registration ids`() {
        val bundle =
            PreKeyBundleMapper()
                .toCrypto(
                    NetworkPreKeyBundle(
                        identityKey = byteArrayOf(1),
                        signedPreKey = NetworkPreKey(2, byteArrayOf(3), byteArrayOf(4)),
                        kyberPreKey = NetworkPreKey(5, byteArrayOf(6), byteArrayOf(7)),
                        oneTimePreKey = null,
                    ),
                )

        assertEquals(0, bundle.registrationId)
        assertEquals(1, bundle.deviceId)
        assertEquals(CryptoBytes(byteArrayOf(1)), bundle.identityKey)
        assertNull(bundle.oneTimePreKey)
    }
}
