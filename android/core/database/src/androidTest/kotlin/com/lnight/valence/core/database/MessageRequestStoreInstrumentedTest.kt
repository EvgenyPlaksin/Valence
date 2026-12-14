package com.lnight.valence.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MessageRequestStoreInstrumentedTest {
    @Test
    fun acceptingRequestMovesSessionAndMessageAndQueuesReceiptAtomically() =
        runBlocking {
            val database = newDatabase()
            try {
                seedRequest(database)
                val identityKey = ImmutableBytes(byteArrayOf(1, 2, 3))
                val deliveryKey = ImmutableBytes(ByteArray(16))
                val commit =
                    MessageRequestAcceptCommit(
                        senderMailboxId = MailboxId(SENDER_MAILBOX_ID),
                        contact =
                            Contact(
                                id = ContactId(CONTACT_ID),
                                mailboxId = MailboxId(SENDER_MAILBOX_ID),
                                displayName = "Riley",
                                createdAtMillis = NOW_MILLIS,
                                trustState = ContactTrustState.TOFU,
                            ),
                        contactKeys =
                            ContactKeyStorage(
                                contactId = CONTACT_ID,
                                identityKey = identityKey,
                                deliveryKey = deliveryKey,
                                safetyNumberHash = null,
                                trustState = ContactTrustState.TOFU,
                                acceptedDeliveryKeyGeneration = 1,
                            ),
                        conversationId = ConversationId(CONVERSATION_ID),
                        messages = listOf(inboundMessage()),
                        receiptCandidates =
                            listOf(
                                DeliveryReceiptOutboxCandidate(
                                    controlId = "receipt-1",
                                    payloadBlob = ImmutableBytes(byteArrayOf(4, 5)),
                                    nextAttemptAtMillis = NOW_MILLIS + 250,
                                    expiresAtMillis = NOW_MILLIS + 30_000,
                                ),
                            ),
                        nowMillis = NOW_MILLIS,
                    )

                val result = store(database).accept(commit)

                assertEquals(MessageRequestStoreResult.Accepted(ContactId(CONTACT_ID)), result)
                assertNotNull(database.contactDao().getContact(CONTACT_ID))
                assertNull(database.messageRequestDao().getForMailbox(SENDER_MAILBOX_ID).firstOrNull())
                assertNull(database.pendingSenderSessionDao().get(SENDER_MAILBOX_ID))
                assertNotNull(database.sessionDao().getSession(CONTACT_ID))
                assertNotNull(database.messageDao().getMessage("message-1"))
                assertEquals(CONTACT_ID, database.controlOutboxDao().get("receipt-1")?.contactId)
                assertEquals(1, database.conversationDao().getConversation(CONVERSATION_ID)?.unreadCount)
            } finally {
                database.close()
            }
        }

    @Test
    fun decliningRequestDeletesPreviewButRetainsPendingSession() =
        runBlocking {
            val database = newDatabase()
            try {
                seedRequest(database)

                val result = store(database).decline(SENDER_MAILBOX_ID)

                assertEquals(MessageRequestStoreResult.Deleted, result)
                assertNull(database.messageRequestDao().getForMailbox(SENDER_MAILBOX_ID).firstOrNull())
                assertNotNull(database.pendingSenderSessionDao().get(SENDER_MAILBOX_ID))
            } finally {
                database.close()
            }
        }

    @Test
    fun blockingRequestRemovesPreviewAndPendingSessionAndPersistsBlockedContact() =
        runBlocking {
            val database = newDatabase()
            try {
                seedRequest(database)
                val contact =
                    Contact(
                        id = ContactId(CONTACT_ID),
                        mailboxId = MailboxId(SENDER_MAILBOX_ID),
                        displayName = "Riley",
                        createdAtMillis = NOW_MILLIS,
                        trustState = ContactTrustState.PENDING_TOFU,
                        blocked = true,
                    )

                val result =
                    store(database).block(
                        contact,
                        ContactKeyStorage(
                            contactId = CONTACT_ID,
                            identityKey = null,
                            deliveryKey = null,
                            safetyNumberHash = null,
                        ),
                        NOW_MILLIS,
                    )

                assertEquals(MessageRequestStoreResult.Deleted, result)
                assertEquals(1, database.contactDao().getContact(CONTACT_ID)?.blocked)
                assertNull(database.messageRequestDao().getForMailbox(SENDER_MAILBOX_ID).firstOrNull())
                assertNull(database.pendingSenderSessionDao().get(SENDER_MAILBOX_ID))
            } finally {
                database.close()
            }
        }

    private suspend fun seedRequest(database: RoomValenceDatabase) {
        database.messageRequestDao().insert(
            MessageRequestEntity(
                requestId = "request-1",
                senderMailboxId = SENDER_MAILBOX_ID,
                serverSeq = 1,
                serverTsMillis = NOW_MILLIS,
                envelope = byteArrayOf(1),
                plaintextPayload = byteArrayOf(2),
                messageId = "message-1",
                kind = MessageKind.Text.ordinal,
                sentAtMillis = NOW_MILLIS,
                replyToId = null,
                body = "hello",
                displayName = "Riley",
                deliveryKey = ByteArray(16),
                deliveryKeyGeneration = 1,
                receivedAtMillis = NOW_MILLIS,
                expiresAtMillis = NOW_MILLIS + 30_000,
            ),
        )
        database.pendingSenderSessionDao().put(
            PendingSenderSessionEntity(
                senderMailboxId = SENDER_MAILBOX_ID,
                verifiedIdentityKey = byteArrayOf(1, 2, 3),
                recordBlob = byteArrayOf(4, 5),
                recordIv = byteArrayOf(6),
                recordVersion = 1,
                sessionRevision = 0,
                updatedAtMillis = NOW_MILLIS,
                expiresAtMillis = NOW_MILLIS + 30_000,
            ),
        )
    }

    private fun inboundMessage() =
        Message(
            id = MessageId("message-1"),
            conversationId = ConversationId(CONVERSATION_ID),
            direction = MessageDirection.Inbound,
            status = MessageStatus.Delivered,
            kind = MessageKind.Text,
            body = "hello",
            replyToId = null,
            sentAtMillis = NOW_MILLIS,
            serverSeq = 1,
            serverTsMillis = NOW_MILLIS,
            receivedAtMillis = NOW_MILLIS,
            createdAtMillis = NOW_MILLIS,
        )

    private fun newDatabase() =
        Room
            .inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                RoomValenceDatabase::class.java,
            ).allowMainThreadQueries()
            .build()

    private fun store(database: RoomValenceDatabase) =
        MessageRequestStoreImpl(
            database,
            ContactEntityMapper(),
            ConversationEntityMapper(),
            MessageEntityMapper(),
        )

    private companion object {
        const val SENDER_MAILBOX_ID = "mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa"
        const val CONTACT_ID = "contact-1"
        const val CONVERSATION_ID = "conversation-1"
        const val NOW_MILLIS = 2_000L
    }
}
