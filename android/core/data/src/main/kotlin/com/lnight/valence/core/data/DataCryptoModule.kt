package com.lnight.valence.core.data

import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.database.DatabasePassphraseProvider
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.VoiceMemoRepository
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.model.repository.IdentityChangeObserver
import com.lnight.valence.core.model.repository.InboundConnectionController
import com.lnight.valence.core.model.repository.MessageRepository
import com.lnight.valence.core.model.repository.MessageRequestRepository
import com.lnight.valence.core.model.repository.NotificationRepository
import com.lnight.valence.core.model.repository.OutboundDrainCoordinator
import com.lnight.valence.core.model.repository.OwnInviteRepository
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.core.model.repository.SessionRepository
import com.lnight.valence.core.model.repository.UnknownSenderMessageRequestRepository
import com.lnight.valence.core.network.http.AuthenticatedTokenProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
@Suppress("TooManyFunctions")
internal abstract class DataCryptoModule {
    @Binds
    abstract fun bindDatabasePassphraseProvider(
        implementation: CryptoDatabasePassphraseProvider,
    ): DatabasePassphraseProvider

    @Binds
    abstract fun bindSignalStateOperationFactory(
        implementation: SignalStateOperationFactoryImpl,
    ): SignalStateOperationFactory

    @Binds
    abstract fun bindAuthRepository(implementation: AuthRepositoryImpl): AuthRepository

    @Binds
    abstract fun bindAuthenticatedTokenProvider(implementation: AuthRepositoryImpl): AuthenticatedTokenProvider

    @Binds
    abstract fun bindContactRepository(implementation: ContactRepositoryImpl): ContactRepository

    @Binds
    abstract fun bindConversationRepository(implementation: ConversationRepositoryImpl): ConversationRepository

    @Binds
    abstract fun bindSessionRepository(implementation: SessionRepositoryImpl): SessionRepository

    @Binds
    abstract fun bindIdentityChangeObserver(implementation: IdentityChangeEventHub): IdentityChangeObserver

    @Binds
    abstract fun bindInboundQuarantineReplayer(implementation: InboundFrameProcessor): InboundQuarantineReplayer

    @Binds
    abstract fun bindInboundDeliveryPipeline(implementation: InboundFrameProcessor): InboundDeliveryPipeline

    @Binds
    abstract fun bindMessageRepository(implementation: MessageRepositoryImpl): MessageRepository

    @Binds
    abstract fun bindAttachmentTransferRepository(
        implementation: AttachmentTransferRepositoryImpl,
    ): AttachmentTransferRepository

    @Binds
    abstract fun bindVoiceMemoRepository(implementation: VoiceMemoRepositoryImpl): VoiceMemoRepository

    @Binds
    abstract fun bindMessageRequestRepository(implementation: MessageRequestRepositoryImpl): MessageRequestRepository

    @Binds
    abstract fun bindNotificationRepository(implementation: NotificationRepositoryImpl): NotificationRepository

    @Binds
    abstract fun bindPreferencesRepository(implementation: PreferencesRepositoryImpl): PreferencesRepository

    @Binds
    abstract fun bindOwnInviteRepository(implementation: OwnInviteRepositoryImpl): OwnInviteRepository

    @Binds
    abstract fun bindUnknownSenderMessageRequestRepository(
        implementation: UnknownSenderMessageRequestRepositoryImpl,
    ): UnknownSenderMessageRequestRepository

    @Binds
    abstract fun bindOutboundDrainCoordinator(implementation: OutboundDrainCoordinatorImpl): OutboundDrainCoordinator

    @Binds
    abstract fun bindInboundConnectionController(
        implementation: InboundConnectionControllerImpl,
    ): InboundConnectionController

    @Binds
    abstract fun bindContactIdentifierGenerator(
        implementation: UuidContactIdentifierGenerator,
    ): ContactIdentifierGenerator

    @Binds
    abstract fun bindIdGenerator(implementation: UuidIdGenerator): IdGenerator
}
