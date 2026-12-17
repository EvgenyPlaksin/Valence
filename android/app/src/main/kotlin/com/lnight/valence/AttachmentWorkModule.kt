package com.lnight.valence

import com.lnight.valence.core.model.repository.AttachmentDownloadWorkScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class AttachmentWorkModule {
    @Binds
    abstract fun bindAttachmentDownloadWorkScheduler(
        implementation: AttachmentDownloadWorkSchedulerImpl,
    ): AttachmentDownloadWorkScheduler
}
