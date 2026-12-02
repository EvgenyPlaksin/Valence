package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.ContactIdentityChangedEvent
import kotlinx.coroutines.flow.SharedFlow

interface IdentityChangeObserver {
    val identityChanges: SharedFlow<ContactIdentityChangedEvent>

    suspend fun notifyIdentityChanged(event: ContactIdentityChangedEvent)
}
