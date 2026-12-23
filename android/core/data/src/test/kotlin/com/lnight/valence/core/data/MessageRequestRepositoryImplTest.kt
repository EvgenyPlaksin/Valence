package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.LocalContactStore
import com.lnight.valence.core.database.LocalMessageRequestStore
import com.lnight.valence.core.database.MessageRequestStorage
import com.lnight.valence.core.database.MessageRequestStoreResult
import com.lnight.valence.core.database.PendingSenderSessionStorage
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.DecodedPlaintext
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.repository.AttachmentDownloadWorkScheduler
import com.lnight.valence.core.model.repository.MessageRequestResult
import com.lnight.valence.core.model.repository.OutboundDrainCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class MessageRequestRepositoryImplTest {
    @Test
    fun acceptingRequestWithAttachmentSchedulesDownload() =
        runBlocking {
            var schedules = 0
            val result = repository(scheduleDownload = { schedules++ }).accept(MAILBOX_ID)

            assertTrue(result is MessageRequestResult.Accepted)
            assertEquals(1, schedules)
        }

    @Test
    fun acceptingRequestWithoutAttachmentDoesNotScheduleDownload() =
        runBlocking {
            var schedules = 0
            val result =
                repository(
                    scheduleDownload = { schedules++ },
                    attachments = emptyList(),
                ).accept(MAILBOX_ID)

            assertTrue(result is MessageRequestResult.Accepted)
            assertEquals(0, schedules)
        }

    @Suppress("LongMethod", "ThrowsCount")
    private fun repository(
        scheduleDownload: () -> Unit,
        attachments: List<AttachmentReference> = listOf(ATTACHMENT),
    ): MessageRequestRepositoryImpl {
        val plaintext =
            Plaintext(
                kind = MessageKind.Attachment,
                messageId = MessageId(MESSAGE_ID),
                sentAt = SENT_AT_MILLIS,
                conversationId = ConversationId("staged-conversation"),
                body = null,
                replyToId = null,
                attachments = attachments,
            )
        val codec =
            object : PlaintextCodec {
                override fun encode(plaintext: Plaintext): PlaintextCodecResult<ByteArray> = error("Unused")

                override fun encodeControl(
                    control: PlaintextControl,
                    messageId: MessageId,
                    sentAtMillis: Long,
                ): PlaintextCodecResult<ByteArray> = PlaintextCodecResult.Success(byteArrayOf(7))

                override fun decode(bytes: ByteArray): PlaintextCodecResult<DecodedPlaintext> =
                    PlaintextCodecResult.Success(DecodedPlaintext.Message(plaintext))
            }
        val request =
            MessageRequestStorage(
                requestId = "request-id",
                senderMailboxId = MAILBOX_ID.value,
                serverSeq = 1,
                serverTsMillis = SENT_AT_MILLIS,
                envelope = ImmutableBytes(byteArrayOf(1)),
                plaintextPayload = ImmutableBytes(byteArrayOf(2)),
                messageId = MESSAGE_ID,
                kind = MessageKind.Attachment.ordinal,
                sentAtMillis = SENT_AT_MILLIS,
                replyToId = null,
                body = null,
                displayName = "Sender",
                deliveryKey = ImmutableBytes(byteArrayOf(3)),
                deliveryKeyGeneration = 1,
                receivedAtMillis = SENT_AT_MILLIS,
                expiresAtMillis = SENT_AT_MILLIS + 100_000,
            )
        val pendingSession =
            PendingSenderSessionStorage(
                senderMailboxId = MAILBOX_ID.value,
                verifiedIdentityKey = ImmutableBytes(byteArrayOf(4)),
                recordBlob = ImmutableBytes(byteArrayOf(5)),
                recordIv = ImmutableBytes(byteArrayOf(6)),
                recordVersion = 1,
                expectedSessionRevision = null,
                updatedAtMillis = SENT_AT_MILLIS,
                expiresAtMillis = SENT_AT_MILLIS + 100_000,
            )
        val messageRequestStore =
            Proxy.newProxyInstance(
                LocalMessageRequestStore::class.java.classLoader,
                arrayOf(LocalMessageRequestStore::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "requestsForMailbox" -> listOf(request)
                    "pendingSession" -> pendingSession
                    "accept" -> MessageRequestStoreResult.Accepted(ContactId("accepted-contact"))
                    else -> throw UnsupportedOperationException(method.name)
                }
            } as LocalMessageRequestStore
        val contactStore =
            Proxy.newProxyInstance(
                LocalContactStore::class.java.classLoader,
                arrayOf(LocalContactStore::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "getSecurityByMailboxId",
                    "getContact",
                    -> null

                    else -> throw UnsupportedOperationException(method.name)
                }
            } as LocalContactStore
        val database =
            Proxy.newProxyInstance(
                ValenceDatabase::class.java.classLoader,
                arrayOf(ValenceDatabase::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "getMessageRequestStore" -> messageRequestStore
                    "getContactStore" -> contactStore
                    "close" -> Unit
                    else -> throw UnsupportedOperationException(method.name)
                }
            } as ValenceDatabase
        return MessageRequestRepositoryImpl(
            databaseProvider =
                object : ValenceDatabaseProvider {
                    override suspend fun open(): DatabaseOpenResult = DatabaseOpenResult.Opened(database)

                    override suspend fun close() = Unit
                },
            contactIdentifiers =
                object : ContactIdentifierGenerator {
                    override fun newContactId() = ContactId("accepted-contact")

                    override fun newConversationId() = ConversationId("accepted-conversation")
                },
            idGenerator =
                object : IdGenerator {
                    override fun newMessageId() = MessageId("receipt-id")

                    override fun newConversationId() = ConversationId("unused")
                },
            plaintextCodec = codec,
            messageRequestMessageMapper = MessageRequestMessageMapper(codec),
            quarantineReplayer =
                object : InboundQuarantineReplayer {
                    override suspend fun replayForMailbox(mailboxId: String) = Unit
                },
            attachmentDownloadWorkScheduler =
                object : AttachmentDownloadWorkScheduler {
                    override fun scheduleNow() = scheduleDownload()
                },
            outboundDrainCoordinator =
                object : OutboundDrainCoordinator {
                    override suspend fun drainDue(): Long? = null
                },
            clock =
                object : Clock {
                    override fun nowMillis() = SENT_AT_MILLIS
                },
            dispatchers =
                object : DispatcherProvider {
                    override val main = Dispatchers.Unconfined
                    override val io = Dispatchers.Unconfined
                    override val default = Dispatchers.Unconfined
                },
        )
    }

    private companion object {
        val MAILBOX_ID = MailboxId("mbx_synthetic")
        const val MESSAGE_ID = "message-id"
        const val SENT_AT_MILLIS = 1_000L
        val ATTACHMENT =
            AttachmentReference(
                blobId = "opaque-test-id",
                key = "synthetic-test-reference",
                contentType = "image/jpeg",
                sizeBytes = 1,
            )
    }
}
