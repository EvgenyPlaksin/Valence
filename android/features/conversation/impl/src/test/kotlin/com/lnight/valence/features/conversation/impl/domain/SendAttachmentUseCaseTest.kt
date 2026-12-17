package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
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
            val transfer = FakeAttachmentTransferRepository(Result.success(attachment))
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
            assertEquals(MessageKind.Attachment, messages.enqueuedMessage?.kind)
            assertEquals("private-file", transfer.uploadedPath)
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
        private val uploadResult: Result<AttachmentReference>,
    ) : AttachmentTransferRepository {
        var uploadedPath: String? = null

        override suspend fun upload(
            sourcePath: String,
            fileName: String?,
            contentType: String,
            durationMs: Long?,
            waveform: List<Int>?,
        ): Result<AttachmentReference> {
            uploadedPath = sourcePath
            return uploadResult
        }

        override suspend fun downloadPending(): Result<Unit> = Result.success(Unit)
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
