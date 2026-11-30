package com.lnight.valence.core.crypto

import com.lnight.valence.core.model.MailboxId
import java.nio.ByteBuffer
import java.util.UUID
import javax.inject.Inject

internal class MailboxUuidMapper
    @Inject
    constructor() {
        private val alphabet = "abcdefghijklmnopqrstuvwxyz234567"

        fun toUuid(mailboxId: MailboxId): UUID? {
            val value = mailboxId.value
            if (
                !value.startsWith(MAILBOX_PREFIX) ||
                value.length != MAILBOX_PREFIX.length + ENCODED_LENGTH ||
                value.substring(MAILBOX_PREFIX.length).any { it !in alphabet }
            ) {
                return null
            }
            val encoded = value.substring(MAILBOX_PREFIX.length)
            val decoded = ByteArray(UUID_BYTE_LENGTH)
            var buffer = 0
            var bits = 0
            var index = 0
            for (char in encoded) {
                buffer = (buffer shl BASE32_BITS_PER_CHAR) or alphabet.indexOf(char)
                bits += BASE32_BITS_PER_CHAR
                if (bits >= BITS_PER_BYTE) {
                    bits -= BITS_PER_BYTE
                    decoded[index++] = (buffer shr bits).toByte()
                    buffer = buffer and ((1 shl bits) - 1)
                }
            }
            return if (buffer == 0 && index == decoded.size) {
                val bytes = ByteBuffer.wrap(decoded)
                UUID(bytes.long, bytes.long)
            } else {
                null
            }
        }

        fun fromUuid(value: String): MailboxId? {
            val uuid =
                runCatching { UUID.fromString(value) }
                    .getOrNull()
                    ?.takeIf { it.toString() == value }
                    ?: return null
            val bytes =
                ByteBuffer
                    .allocate(UUID_BYTE_LENGTH)
                    .putLong(uuid.mostSignificantBits)
                    .putLong(uuid.leastSignificantBits)
                    .array()
            val encoded = StringBuilder()
            var buffer = 0
            var bits = 0
            for (byte in bytes) {
                buffer = (buffer shl BITS_PER_BYTE) or (byte.toInt() and UNSIGNED_BYTE_MASK)
                bits += BITS_PER_BYTE
                while (bits >= BASE32_BITS_PER_CHAR) {
                    bits -= BASE32_BITS_PER_CHAR
                    encoded.append(alphabet[(buffer shr bits) and BASE32_CHAR_MASK])
                    buffer = buffer and ((1 shl bits) - 1)
                }
            }
            if (bits > 0) {
                encoded.append(alphabet[(buffer shl (BASE32_BITS_PER_CHAR - bits)) and BASE32_CHAR_MASK])
            }
            val mailboxId = MailboxId("$MAILBOX_PREFIX$encoded")
            return mailboxId.takeIf { toUuid(it) == uuid }
        }

        private companion object {
            const val MAILBOX_PREFIX = "mbx_"
            const val ENCODED_LENGTH = 26
            const val UUID_BYTE_LENGTH = 16
            const val BASE32_BITS_PER_CHAR = 5
            const val BITS_PER_BYTE = 8
            const val BASE32_CHAR_MASK = 0x1f
            const val UNSIGNED_BYTE_MASK = 0xff
        }
    }
