package com.lnight.valence.core.model

sealed interface DecodedPlaintext {
    data class Message(
        val plaintext: Plaintext,
    ) : DecodedPlaintext

    data class Control(
        val messageId: MessageId,
        val sentAtMillis: Long,
        val value: PlaintextControl,
    ) : DecodedPlaintext
}
