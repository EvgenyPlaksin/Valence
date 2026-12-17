package com.lnight.valence.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.OutboxState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ConversationSummaryInstrumentedTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val dispatchers =
        object : DispatcherProvider {
            override val main = Dispatchers.Main
            override val io = Dispatchers.IO
            override val default = Dispatchers.Default
        }

    @Test
    fun deletingUnreadInboundRecalculatesSummaryAndUnreadCount() =
        runBlocking {
            withDatabase { database ->
                val contactId = ContactId("delete-contact")
                val conversationId = ConversationId("delete-conversation")
                seedContact(database, contactId)
                seedConversation(database, contactId, conversationId)
                val databaseRows = (database as ValenceDatabaseImpl).roomDatabase
                databaseRows.conversationDao().clearUnreadCount(conversationId.value)
                val inboundId = MessageId("delete-inbound")
                databaseRows.messageDao().insertMessage(
                    MessageEntity(
                        messageId = inboundId.value,
                        conversationId = conversationId.value,
                        direction = MessageDirection.Inbound.ordinal,
                        status = MessageStatus.Pending.ordinal,
                        kind = MessageKind.Text.ordinal,
                        body = "Unread",
                        replyToId = null,
                        sentAtMillis = 2_000L,
                        serverSeq = 1,
                        serverTsMillis = 2_000L,
                        receivedAtMillis = 2_000L,
                        createdAtMillis = 2_000L,
                    ),
                )
                databaseRows.conversationDao().updateSummary(
                    conversationId.value,
                    inboundId.value,
                    2_000L,
                    1,
                )

                val result = database.messageStore.deleteMessageLocally(inboundId)

                assertTrue(result is com.lnight.valence.core.model.repository.MessageDeletionResult.Deleted)
                val conversation = databaseRows.conversationDao().getConversation(conversationId.value)
                assertEquals(MessageId("summary-message"), conversation?.lastMessageId?.let(::MessageId))
                assertEquals(1_000L, conversation?.lastMessageAtMillis)
                assertEquals(0, conversation?.unreadCount)
                assertEquals(null, databaseRows.messageDao().getMessage(inboundId.value))
                assertTrue(databaseRows.sessionDao().getSession(contactId.value) == null)
            }
        }

    @Test
    fun deletingMessageCascadesAttachmentAndRemovesCachedFile() =
        runBlocking {
            withDatabase { database ->
                val contactId = ContactId("attachment-delete-contact")
                val conversationId = ConversationId("attachment-delete-conversation")
                seedContact(database, contactId)
                seedConversation(database, contactId, conversationId)
                val room = (database as ValenceDatabaseImpl).roomDatabase
                val messageId = MessageId("attachment-delete-message")
                room.messageDao().insertMessage(
                    MessageEntity(
                        messageId = messageId.value,
                        conversationId = conversationId.value,
                        direction = MessageDirection.Inbound.ordinal,
                        status = MessageStatus.Delivered.ordinal,
                        kind = MessageKind.Attachment.ordinal,
                        body = null,
                        replyToId = null,
                        sentAtMillis = 2_000L,
                        serverSeq = 2,
                        serverTsMillis = 2_000L,
                        receivedAtMillis = 2_000L,
                        createdAtMillis = 2_000L,
                    ),
                )
                val attachmentsDirectory = File(context.noBackupFilesDir, "attachments")
                assertTrue(attachmentsDirectory.mkdirs() || attachmentsDirectory.isDirectory)
                val cachedFile = File.createTempFile("attachment-cache-", ".bin", attachmentsDirectory)
                room.attachmentDao().insertAttachments(
                    listOf(
                        MessageAttachmentEntity(
                            id = "attachment-delete-row",
                            messageId = messageId.value,
                            blobId = "blob-capability",
                            encryptionKey = byteArrayOf(),
                            digest = "",
                            contentType = "application/octet-stream",
                            sizeBytes = 1,
                            fileName = null,
                            durationMs = null,
                            waveform = null,
                            localPath = cachedFile.absolutePath,
                            transferState = AttachmentTransferState.DOWNLOADED.ordinal,
                        ),
                    ),
                )

                val result = database.messageStore.deleteMessageLocally(messageId)

                assertTrue(result is com.lnight.valence.core.model.repository.MessageDeletionResult.Deleted)
                assertEquals(0, room.attachmentDao().countForMessage(messageId.value))
                assertTrue(!cachedFile.exists())
            }
        }

    @Test
    fun detailEmitsContactAndEmptyMessagesWithoutConversationRow() =
        runBlocking {
            withDatabase { database ->
                val contactId = ContactId("detail-contact")
                seedContact(database, contactId)
                val detail =
                    database.conversationStore
                        .observeConversationByContactId(contactId)
                        .first()
                assertEquals(null, detail)
                assertEquals(contactId, database.contactStore.getContact(contactId)?.id)
            }
        }

    @Test
    fun retryMovesFailedMessageBackToPendingAndCreatesReadyOutbox() =
        runBlocking {
            withDatabase { database ->
                val contactId = ContactId("retry-contact")
                val conversationId = ConversationId("retry-conversation")
                seedContact(database, contactId)
                seedConversation(database, contactId, conversationId)
                val databaseRows = (database as ValenceDatabaseImpl).roomDatabase
                val messageId = MessageId("summary-message")
                databaseRows.messageDao().updateStatus(messageId.value, MessageStatus.Failed.ordinal)

                val result = database.messageStore.retryMessage(messageId, 2_000L)

                assertTrue(result is com.lnight.valence.core.model.repository.MessageRetryResult.Retried)
                assertEquals(
                    MessageStatus.Pending,
                    databaseRows.messageDao().getMessage(messageId.value)?.let {
                        MessageStatus.entries[it.status]
                    },
                )
                assertEquals(OutboxState.Ready.ordinal, databaseRows.outboxDao().getOutbox(messageId.value)?.state)
            }
        }

    @Test
    fun summaryQueryMapsContactConversationAndLastMessage() {
        withDatabase { database ->
            seedSummary(database)
            val summary =
                database.conversationStore
                    .observeSummaries()
                    .first()
                    .single()

            assertSummary(summary)
        }
    }

    @Test
    fun summaryQueryReactsToPausedDeliveryKeyState() {
        withDatabase { database ->
            seedSummary(database)
            val contactId = ContactId("summary-contact")
            val databaseRows = (database as ValenceDatabaseImpl).roomDatabase
            val firstEmission = CompletableDeferred<ConversationSummary>()
            val secondEmission = CompletableDeferred<ConversationSummary>()
            val collection =
                launch {
                    var isFirst = true
                    database.conversationStore.observeSummaries().collect { rows ->
                        if (isFirst) {
                            firstEmission.complete(rows.single())
                            isFirst = false
                        } else {
                            secondEmission.complete(rows.single())
                        }
                    }
                }

            val initial = firstEmission.await()
            databaseRows.outboxDao().pauseForContact(contactId.value)
            val updated = secondEmission.await()
            collection.cancel()

            assertFalse(initial.hasStaleDeliveryKey)
            assertTrue(updated.hasStaleDeliveryKey)
        }
    }

    private suspend fun seedSummary(database: ValenceDatabase) {
        val contactId = ContactId("summary-contact")
        val conversationId = ConversationId("summary-conversation")
        seedContact(database, contactId)
        seedConversation(database, contactId, conversationId)
    }

    private suspend fun seedContact(
        database: ValenceDatabase,
        contactId: ContactId,
    ) {
        database.contactStore.putContact(
            Contact(
                id = contactId,
                mailboxId = MailboxId("mbx_summary_contact"),
                displayName = "Maya",
                createdAtMillis = 100L,
                trustState = ContactTrustState.VERIFIED,
            ),
            ContactKeyStorage(
                contactId = contactId.value,
                identityKey = null,
                deliveryKey = ImmutableBytes(ByteArray(16)),
                safetyNumberHash = null,
                trustState = ContactTrustState.VERIFIED,
            ),
        )
    }

    private suspend fun seedConversation(
        database: ValenceDatabase,
        contactId: ContactId,
        conversationId: ConversationId,
    ) {
        database.conversationStore.putConversation(
            Conversation(
                id = conversationId,
                contactId = contactId,
                lastMessageId = null,
                lastMessageAtMillis = null,
                unreadCount = 3,
                pinned = true,
                mutedUntilMillis = 10_000L,
            ),
        )
        database.messageStore.enqueue(
            contactId,
            Message(
                id = MessageId("summary-message"),
                conversationId = conversationId,
                direction = MessageDirection.Outbound,
                status = MessageStatus.Pending,
                kind = MessageKind.Text,
                body = "See you soon",
                replyToId = null,
                sentAtMillis = 1_000L,
                serverSeq = null,
                serverTsMillis = null,
                receivedAtMillis = null,
                createdAtMillis = 1_000L,
            ),
        )
    }

    private fun assertSummary(summary: ConversationSummary) {
        assertEquals(ConversationId("summary-conversation"), summary.conversationId)
        assertEquals(ContactId("summary-contact"), summary.contactId)
        assertEquals("Maya", summary.contactDisplayName)
        assertEquals(ContactTrustState.VERIFIED, summary.contactTrustState)
        assertEquals(MessageKind.Text, summary.lastMessageKind)
        assertEquals("See you soon", summary.lastMessagePreview)
        assertEquals(1_000L, summary.lastMessageAtMillis)
        assertEquals(3, summary.unreadCount)
        assertTrue(summary.pinned)
        assertEquals(10_000L, summary.mutedUntilMillis)
        assertEquals("mbx_summary_contact".hashCode(), summary.avatarStyleKey)
        assertFalse(summary.hasStaleDeliveryKey)
    }

    private fun withDatabase(block: suspend CoroutineScope.(ValenceDatabase) -> Unit) =
        runBlocking {
            val database = openInMemory()
            try {
                block(database)
            } finally {
                database.close()
            }
        }

    private suspend fun openInMemory(): ValenceDatabase =
        when (
            val result =
                ValenceDatabaseFactory.openInMemory(
                    context,
                    object : DatabasePassphraseProvider {
                        override suspend fun takePassphrase(): DatabasePassphraseResult =
                            DatabasePassphraseResult.Available(ByteArray(32))
                    },
                    dispatchers,
                )
        ) {
            is DatabaseOpenResult.Opened -> result.database
            is DatabaseOpenResult.OpenFailed -> throw AssertionError(result.cause)
            DatabaseOpenResult.PassphraseUnavailable -> throw AssertionError(DatabaseOpenResult.PassphraseUnavailable)
        }
}
