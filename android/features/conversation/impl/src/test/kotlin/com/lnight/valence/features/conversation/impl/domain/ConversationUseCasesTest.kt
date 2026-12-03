package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationDetail
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import com.lnight.valence.core.model.repository.MessageRepository
import com.lnight.valence.core.model.repository.MessageRetryResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ConversationUseCasesTest {
    @Test
    fun observeConversationDetailEmitsRepositoryDetail() =
        runBlocking {
            val detail =
                ConversationDetail(
                    contact =
                        Contact(
                            id = ContactId("contact-1"),
                            mailboxId = MailboxId("mbx_test"),
                            displayName = "Maya",
                            createdAtMillis = 1L,
                            trustState = ContactTrustState.VERIFIED,
                        ),
                    conversation = null,
                    messages = emptyList(),
                    hasStaleDeliveryKey = false,
                )
            val repository =
                object : ConversationRepository {
                    override fun observeConversations(): Flow<List<Conversation>> = flowOf(emptyList())

                    override fun observeConversation(conversationId: com.lnight.valence.core.model.ConversationId) =
                        flowOf(null)

                    override fun observeConversationDetail(contactId: ContactId): Flow<ConversationDetail?> =
                        flowOf(detail)

                    override fun observeSummaries(): Flow<List<ConversationSummary>> = flowOf(emptyList())
                }

            assertEquals(detail, ObserveConversationDetailUseCase(repository)(ContactId("contact-1")).first())
        }

    @Test
    fun retryMessageReturnsRepositoryRetryResult() =
        runBlocking {
            val repository =
                object : MessageRepository {
                    override suspend fun enqueue(
                        contactId: ContactId,
                        message: com.lnight.valence.core.model.Message,
                    ): MessageEnqueueResult = error("unused")

                    override fun observeMessages(
                        conversationId: com.lnight.valence.core.model.ConversationId,
                    ): Flow<List<Message>> = flowOf(emptyList())

                    override suspend fun findMessage(messageId: MessageId) = null

                    override suspend fun retryMessage(messageId: MessageId) = MessageRetryResult.NotFailed
                }

            assertEquals(MessageRetryResult.NotFailed, RetryMessageUseCase(repository)(MessageId("message-1")))
        }
}
