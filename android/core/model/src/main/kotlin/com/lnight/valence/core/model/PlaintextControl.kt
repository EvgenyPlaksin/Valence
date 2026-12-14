package com.lnight.valence.core.model

sealed interface PlaintextControl {
    data class DeliveryKeyRotation(
        val deliveryKey: String,
        val generation: Long,
    ) : PlaintextControl

    data class DeliveryReceipt(
        val targetMessageIds: List<MessageId>,
    ) : PlaintextControl
}
