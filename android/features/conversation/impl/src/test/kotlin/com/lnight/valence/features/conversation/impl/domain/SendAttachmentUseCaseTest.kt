package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.model.AttachmentLocalState
import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentState
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ImageSendMode
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.StagedAttachment
import com.lnight.valence.core.model.UploadedAttachment
import com.lnight.valence.core.model.repository.MessageDeletionResult
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import com.lnight.valence.core.model.repository.MessageRepository
import com.lnight.valence.core.model.repository.MessageRetryResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SendAttachmentUseCaseTest {
    @Test
    fun uploadedAttachmentIsIncludedInEnqueuedMessage() =
        runTest {
            val attachment =
                AttachmentReference(
                    blobId = "test-blob",
                    key = "",
                    contentType = "image/jpeg",
                    sizeBytes = 1,
                    digest = "",
                )
            val transfer =
                FakeAttachmentTransferRepository(Result.success(UploadedAttachment(attachment, "cached-file")))
            val messages = FakeMessageRepository()
            val useCase =
                SendAttachmentUseCase(
                    attachmentTransferRepository = transfer,
                    messageRepository = messages,
                    idGenerator =
                        object : IdGenerator {
                            override fun newMessageId() = MessageId("attachment-message")

                            override fun newConversationId() = ConversationId("attachment-conversation")
                        },
                    clock =
                        object : Clock {
                            override fun nowMillis() = 42L
                        },
                )

            val result =
                useCase(
                    contactId = ContactId("contact"),
                    sourcePath = "private-file",
                    fileName = "photo.jpg",
                    contentType = "image/jpeg",
                )

            assertTrue(result is com.lnight.valence.core.common.AppResult.Success)
            assertEquals(listOf(attachment), messages.enqueuedMessage?.attachments)
            assertEquals(
                listOf(AttachmentLocalState(attachment.blobId, AttachmentState.UPLOADED, "cached-file")),
                messages.enqueuedMessage?.localAttachments,
            )
            assertEquals(MessageKind.Attachment, messages.enqueuedMessage?.kind)
            assertEquals("private-file", transfer.uploadedPath)
            assertEquals(ImageSendMode.Standard, transfer.uploadedImageSendMode)
        }

    @Test
    fun imageCaptionAndHdModeArePassedThroughToEnqueuedMessage() =
        runTest {
            val transfer =
                FakeAttachmentTransferRepository(
                    Result.success(
                        UploadedAttachment(
                            AttachmentReference(
                                blobId = "image-blob",
                                key = "",
                                contentType = "image/jpeg",
                                sizeBytes = 1,
                                digest = "",
                            ),
                            "cached-image",
                        ),
                    ),
                )
            val messages = FakeMessageRepository()
            val useCase =
                SendAttachmentUseCase(
                    attachmentTransferRepository = transfer,
                    messageRepository = messages,
                    idGenerator =
                        object : IdGenerator {
                            override fun newMessageId() = MessageId("image-message")

                            override fun newConversationId() = ConversationId("image-conversation")
                        },
                    clock =
                        object : Clock {
                            override fun nowMillis() = 42L
                        },
                )

            useCase(
                ContactId("contact"),
                "private-image",
                "photo.jpg",
                "image/jpeg",
                caption = "  Morning view  ",
                imageSendMode = ImageSendMode.HighDefinition,
            )

            assertEquals("Morning view", messages.enqueuedMessage?.body)
            assertEquals(ImageSendMode.HighDefinition, transfer.uploadedImageSendMode)
        }

    @Test
    fun uploadFailureDoesNotEnqueueMessage() =
        runTest {
            val messages = FakeMessageRepository()
            val useCase =
                SendAttachmentUseCase(
                    attachmentTransferRepository =
                        FakeAttachmentTransferRepository(Result.failure(IllegalStateException())),
                    messageRepository = messages,
                    idGenerator =
                        object : IdGenerator {
                            override fun newMessageId() = MessageId("attachment-message")

                            override fun newConversationId() = ConversationId("attachment-conversation")
                        },
                    clock =
                        object : Clock {
                            override fun nowMillis() = 42L
                        },
                )

            val result =
                useCase(
                    contactId = ContactId("contact"),
                    sourcePath = "private-file",
                    fileName = null,
                    contentType = "application/octet-stream",
                )

            assertTrue(result is com.lnight.valence.core.common.AppResult.Failure)
            assertEquals(null, messages.enqueuedMessage)
        }

    private class FakeAttachmentTransferRepository(
        private val uploadResult: Result<UploadedAttachment>,
    ) : AttachmentTransferRepository {
        var uploadedPath: String? = null
        var uploadedImageSendMode: ImageSendMode? = null

        override fun observeConversation(conversationId: ConversationId): Flow<List<AttachmentPresentation>> =
            emptyFlow()

        override suspend fun stageSource(uri: String): Result<StagedAttachment> =
            Result.failure(UnsupportedOperationException())

        override suspend fun upload(
            sourcePath: String,
            fileName: String?,
            contentType: String,
            durationMs: Long?,
            waveform: List<Int>?,
            imageSendMode: ImageSendMode,
        ): Result<UploadedAttachment> {
            uploadedPath = sourcePath
            uploadedImageSendMode = imageSendMode
            return uploadResult
        }

        override suspend fun loadImageForViewer(localPath: String): Result<ByteArray> =
            Result.failure(UnsupportedOperationException())

        override suspend fun downloadPending(): Result<Unit> = Result.success(Unit)

        override suspend fun copyForExternalUse(localPath: String): Result<String> =
            Result.failure(UnsupportedOperationException())

        override suspend fun deleteStagedFile(filePath: String) = Unit

        override suspend fun deleteTemporarySource(filePath: String) = Unit

        override suspend fun deleteCachedFile(filePath: String) = Unit
    }

    private class FakeMessageRepository : MessageRepository {
        var enqueuedMessage: Message? = null

        override suspend fun enqueue(
            contactId: ContactId,
            message: Message,
        ): MessageEnqueueResult {
            enqueuedMessage = message
            return MessageEnqueueResult.Enqueued(message)
        }

        override fun observeMessages(conversationId: ConversationId): Flow<List<Message>> = emptyFlow()

        override suspend fun findMessage(messageId: MessageId): Message? = null

        override suspend fun deleteMessageLocally(messageId: MessageId): MessageDeletionResult =
            MessageDeletionResult.NotFound

        override suspend fun retryMessage(messageId: MessageId): MessageRetryResult = MessageRetryResult.NotFound
    }
}
