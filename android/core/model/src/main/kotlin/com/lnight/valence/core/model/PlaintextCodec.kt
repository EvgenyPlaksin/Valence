package com.lnight.valence.core.model

interface PlaintextCodec {
    fun encode(plaintext: Plaintext): PlaintextCodecResult<ByteArray>

    fun encodeControl(
        control: PlaintextControl,
        messageId: MessageId,
        sentAtMillis: Long,
    ): PlaintextCodecResult<ByteArray>

    fun decode(bytes: ByteArray): PlaintextCodecResult<DecodedPlaintext>
}

sealed interface PlaintextCodecResult<out T> {
    data class Success<T>(
        val value: T,
    ) : PlaintextCodecResult<T>

    data class Failure(
        val reason: PlaintextCodecFailure,
    ) : PlaintextCodecResult<Nothing>
}

enum class PlaintextCodecFailure {
    InvalidPayload,
    MalformedUtf8,
    UnsupportedAttachments,
}
