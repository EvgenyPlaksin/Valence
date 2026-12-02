package com.lnight.valence.core.data

import com.lnight.valence.core.model.ContactId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class ContactOperationCoordinator
    @Inject
    constructor() {
        private val locks = ConcurrentHashMap<ContactId, Mutex>()

        suspend fun <T> withContactLock(
            contactId: ContactId,
            operation: suspend () -> T,
        ): T = locks.computeIfAbsent(contactId) { Mutex() }.withLock { operation() }
    }
