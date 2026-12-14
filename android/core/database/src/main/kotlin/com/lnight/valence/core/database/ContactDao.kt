package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions")
internal interface ContactDao {
    @Query("SELECT * FROM contact ORDER BY display_name ASC")
    fun observeContacts(): Flow<List<ContactEntity>>

    @Query(
        """
        SELECT contact.*, conversation.conversation_id, conversation.muted_until
        FROM contact
        LEFT JOIN conversation ON conversation.contact_id = contact.contact_id
        WHERE contact.blocked = 0
        """,
    )
    fun observeDirectory(): Flow<List<ContactDirectoryRow>>

    @Query("SELECT * FROM contact WHERE blocked = 1 ORDER BY display_name ASC")
    fun observeBlockedContacts(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contact WHERE contact_id = :contactId")
    suspend fun getContact(contactId: String): ContactEntity?

    @Query("SELECT * FROM contact WHERE contact_id = :contactId")
    fun observeContact(contactId: String): Flow<ContactEntity?>

    @Query("SELECT * FROM contact WHERE mailbox_id = :mailboxId")
    suspend fun getContactByMailboxId(mailboxId: String): ContactEntity?

    @Query("SELECT * FROM contact")
    suspend fun getAllContacts(): List<ContactEntity>

    @Query("UPDATE contact SET blocked = :blocked WHERE contact_id = :contactId")
    suspend fun setBlocked(
        contactId: String,
        blocked: Boolean,
    ): Int

    @Query("UPDATE contact SET favorite = :favorite WHERE contact_id = :contactId")
    suspend fun setFavorite(
        contactId: String,
        favorite: Boolean,
    ): Int

    @Query("UPDATE contact SET display_name = :newName WHERE contact_id = :contactId")
    suspend fun updateDisplayName(
        contactId: String,
        newName: String,
    ): Int

    @Insert
    suspend fun insertContact(entity: ContactEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertContactIfAbsent(entity: ContactEntity): Long

    @Query(
        """
        UPDATE contact
        SET identity_key = :identityKey, trust_state = :trustState
        WHERE contact_id = :contactId AND identity_key IS NULL AND trust_state = :pendingState
        """,
    )
    suspend fun pinFirstIdentity(
        contactId: String,
        identityKey: ByteArray,
        trustState: Int,
        pendingState: Int,
    ): Int

    @Query(
        """
        UPDATE contact
        SET pending_identity_key = :identityKey, trust_state = :changedState
        WHERE contact_id = :contactId AND identity_key IS NOT NULL
            AND identity_key != :identityKey AND trust_state != :changedState
        """,
    )
    suspend fun markIdentityChanged(
        contactId: String,
        identityKey: ByteArray,
        changedState: Int,
    ): Int

    @Query(
        """
        UPDATE contact
        SET identity_key = pending_identity_key,
            pending_identity_key = NULL,
            trust_state = :trustState,
            safety_number_hash = :safetyNumberHash
        WHERE contact_id = :contactId AND trust_state = :changedState
            AND pending_identity_key = :expectedIdentityKey
        """,
    )
    suspend fun promotePendingIdentity(
        contactId: String,
        expectedIdentityKey: ByteArray,
        trustState: Int,
        safetyNumberHash: ByteArray?,
        changedState: Int,
    ): Int

    @Query(
        """
        UPDATE contact
        SET trust_state = :verifiedState, safety_number_hash = :safetyNumberHash
        WHERE contact_id = :contactId AND trust_state = :tofuState
            AND identity_key = :expectedIdentityKey
        """,
    )
    suspend fun verifyTofuIdentity(
        contactId: String,
        expectedIdentityKey: ByteArray,
        safetyNumberHash: ByteArray,
        tofuState: Int,
        verifiedState: Int,
    ): Int

    @Query(
        """
        UPDATE contact
        SET trust_state = :verifiedState, safety_number_hash = :safetyNumberHash
        WHERE contact_id = :contactId AND identity_key = :expectedIdentityKey
            AND (trust_state = :tofuState OR trust_state = :verifiedState)
        """,
    )
    suspend fun verifyIdentity(
        contactId: String,
        expectedIdentityKey: ByteArray,
        safetyNumberHash: ByteArray,
        tofuState: Int,
        verifiedState: Int,
    ): Int

    @Query(
        """
        UPDATE contact
        SET delivery_key = :deliveryKey,
            delivery_key_revision = delivery_key_revision + 1,
        accepted_delivery_key_generation = COALESCE(
            :acceptedGeneration,
            accepted_delivery_key_generation
        ),
            display_name = COALESCE(:displayNameOverride, display_name)
        WHERE contact_id = :contactId
        """,
    )
    suspend fun updateDeliveryKey(
        contactId: String,
        deliveryKey: ByteArray,
        displayNameOverride: String?,
        acceptedGeneration: Long?,
    ): Int

    @Query(
        """
        UPDATE contact
        SET delivery_key = :deliveryKey,
            delivery_key_revision = delivery_key_revision + 1,
            accepted_delivery_key_generation = :generation
        WHERE contact_id = :contactId
            AND accepted_delivery_key_generation = :expectedGeneration
            AND blocked = 0
        """,
    )
    suspend fun updateAcceptedDeliveryKey(
        contactId: String,
        deliveryKey: ByteArray,
        expectedGeneration: Long,
        generation: Long,
    ): Int

    @Query(
        """
        UPDATE contact
        SET delivery_key = :deliveryKey,
            delivery_key_revision = delivery_key_revision + 1,
            accepted_delivery_key_generation = :generation
        WHERE contact_id = :contactId
            AND accepted_delivery_key_generation = :expectedGeneration
            AND blocked = 0
            AND trust_state != :changedTrustState
        """,
    )
    suspend fun applyDeliveryKeyRotation(
        contactId: String,
        deliveryKey: ByteArray,
        expectedGeneration: Long,
        generation: Long,
        changedTrustState: Int,
    ): Int

    @Query("DELETE FROM contact WHERE contact_id = :contactId")
    suspend fun deleteContact(contactId: String): Int
}
