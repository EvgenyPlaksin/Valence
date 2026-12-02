package com.lnight.valence.core.model

enum class OutboxState {
    Ready,
    PausedDeliveryKey,
    PausedIdentityChanged,
}
