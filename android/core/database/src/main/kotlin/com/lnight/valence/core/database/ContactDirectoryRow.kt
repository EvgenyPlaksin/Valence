package com.lnight.valence.core.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import java.text.Normalizer
import javax.inject.Inject

internal data class ContactDirectoryRow(
    @Embedded val contact: ContactEntity,
    @ColumnInfo(name = "conversation_id") val conversationId: String?,
    @ColumnInfo(name = "muted_until") val mutedUntilMillis: Long?,
)

internal class ContactDirectoryEntryMapper
    @Inject
    constructor(
        private val contactMapper: ContactEntityMapper,
    ) {
        fun toDomain(rows: List<ContactDirectoryRow>): List<ContactDirectoryEntry> =
            rows
                .map { row ->
                    ContactDirectoryEntry(
                        contact = contactMapper.toDomain(row.contact),
                        favorite = row.contact.favorite != 0,
                        conversationId = row.conversationId?.let(::ConversationId),
                        mutedUntilMillis = row.mutedUntilMillis,
                    )
                }.sortedWith(
                    compareBy<ContactDirectoryEntry> { normalizedName(it.contact.displayName) }
                        .thenBy { it.contact.id.value },
                )

        private fun normalizedName(name: String): String =
            Normalizer
                .normalize(name, Normalizer.Form.NFD)
                .replace(COMBINING_MARKS, "")
                .lowercase()

        private companion object {
            val COMBINING_MARKS = Regex("\\p{Mn}+")
        }
    }
