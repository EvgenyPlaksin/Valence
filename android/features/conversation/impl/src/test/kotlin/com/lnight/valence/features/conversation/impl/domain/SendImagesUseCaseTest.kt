package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ImageSendMode
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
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

class SendImagesUseCaseTest {
    @Test
    fun sendsAllImagesWithTrimmedCaptionAndSelectedQuality() =
        runTest {
            val uploaded =
                listOf(
                    UploadedAttachment(reference("first"), "cache-first"),
                    UploadedAttachment(reference("second"), "cache-second"),
                )
            val transfer = FakeAttachmentTransferRepository(uploaded.map(Result.Companion::success))
            val messages = FakeMessageRepository()
            val useCase = sendImagesUseCase(transfer, messages)

            val result =
                useCase(
                    ContactId("contact"),
                    listOf(
                        StagedAttachment("source-first", "first.jpg", "image/jpeg"),
                        StagedAttachment("source-second", "second.jpg", "image/jpeg"),
                    ),
                    "  caption text  ",
                    ImageSendMode.HighDefinition,
                )

            assertTrue(result is com.lnight.valence.core.common.AppResult.Success)
            assertEquals(listOf("source-first", "source-second"), transfer.uploadedPaths)
            assertEquals(listOf(ImageSendMode.HighDefinition, ImageSendMode.HighDefinition), transfer.sendModes)
            assertEquals(listOf(reference("first"), reference("second")), messages.enqueuedMessage?.attachments)
            assertEquals("caption text", messages.enqueuedMessage?.body)
        }

    @Test
    fun failedImageUploadDoesNotEnqueueAndCleansEarlierCachedUploads() =
        runTest {
            val transfer =
                FakeAttachmentTransferRepository(
                    listOf(
                        Result.success(UploadedAttachment(reference("first"), "cache-first")),
                        Result.failure(IllegalStateException()),
                    ),
                )
            val messages = FakeMessageRepository()

            val result =
                sendImagesUseCase(transfer, messages)(
                    ContactId("contact"),
                    listOf(
                        StagedAttachment("source-first", "first.jpg", "image/jpeg"),
                        StagedAttachment("source-second", "second.jpg", "image/jpeg"),
                    ),
                    "",
                    ImageSendMode.Standard,
                )

            assertTrue(result is com.lnight.valence.core.common.AppResult.Failure)
            assertEquals(null, messages.enqueuedMessage)
            assertEquals(listOf("cache-first"), transfer.deletedCachedPaths)
        }

    private fun sendImagesUseCase(
        transfer: FakeAttachmentTransferRepository,
        messages: FakeMessageRepository,
    ) = SendImagesUseCase(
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

    private fun reference(blobId: String) =
        AttachmentReference(
            blobId = blobId,
            key = "",
            contentType = "image/jpeg",
            sizeBytes = 1,
            digest = "",
        )

    private class FakeAttachmentTransferRepository(
        private val uploadResults: List<Result<UploadedAttachment>>,
    ) : AttachmentTransferRepository {
        val uploadedPaths = mutableListOf<String>()
        val sendModes = mutableListOf<ImageSendMode>()
        val deletedCachedPaths = mutableListOf<String>()
        private var nextResult = 0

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
            uploadedPaths += sourcePath
            sendModes += imageSendMode
            return uploadResults[nextResult++]
        }

        override suspend fun loadImageForViewer(localPath: String): Result<ByteArray> =
            Result.failure(UnsupportedOperationException())

        override suspend fun downloadPending(): Result<Unit> = Result.success(Unit)

        override suspend fun copyForExternalUse(localPath: String): Result<String> =
            Result.failure(UnsupportedOperationException())

        override suspend fun deleteStagedFile(filePath: String) = Unit

        override suspend fun deleteTemporarySource(filePath: String) = Unit

        override suspend fun deleteCachedFile(filePath: String) {
            deletedCachedPaths += filePath
        }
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
