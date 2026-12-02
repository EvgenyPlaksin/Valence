package com.lnight.valence.features.auth.api

import kotlinx.coroutines.flow.StateFlow

interface AuthSessionObserver {
    val state: StateFlow<AuthState>
}
