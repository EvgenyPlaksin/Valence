package com.lnight.valence.features.auth.impl

import com.lnight.valence.features.auth.api.AuthSessionObserver
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class AuthFeatureModule {
    @Binds
    abstract fun bindAuthSessionObserver(implementation: AuthSessionObserverImpl): AuthSessionObserver
}
