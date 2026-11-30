package com.lnight.valence.core.crypto

import java.security.MessageDigest

class CryptoBytes(
    bytes: ByteArray,
) {
    private val value = bytes.copyOf()

    fun copyBytes(): ByteArray = value.copyOf()

    override fun equals(other: Any?): Boolean = other is CryptoBytes && MessageDigest.isEqual(value, other.value)

    override fun hashCode(): Int = value.contentHashCode()

    override fun toString(): String = "CryptoBytes(size=${value.size})"
}
