package com.lnight.valence

import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class OutboundWorkModule {
    @Binds
    abstract fun bindOutboundWorkScheduler(implementation: WorkManagerOutboundWorkScheduler): OutboundWorkScheduler
}
