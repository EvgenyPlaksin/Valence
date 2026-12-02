package com.lnight.valence.core.data

import com.lnight.valence.core.model.ContactIdentityChangedEvent
import com.lnight.valence.core.model.repository.IdentityChangeObserver
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class IdentityChangeEventHub
    @Inject
    constructor() : IdentityChangeObserver {
        private val mutableIdentityChanges =
            MutableSharedFlow<ContactIdentityChangedEvent>(extraBufferCapacity = 16)

        override val identityChanges = mutableIdentityChanges.asSharedFlow()

        override suspend fun notifyIdentityChanged(event: ContactIdentityChangedEvent) {
            mutableIdentityChanges.emit(event)
        }
    }
