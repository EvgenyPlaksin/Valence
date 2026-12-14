package com.lnight.valence.core.data

import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.model.MailboxId
import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.inject.Inject

internal data class ParsedContactInvite(
    val mailboxId: MailboxId,
    val deliveryKey: ByteArray,
    val displayName: String,
    val generation: Long?,
)

@Suppress("SwallowedException")
internal class ContactInviteCodec
    @Inject
    constructor(
        private val mailboxUuidMapper: MailboxUuidMapper,
    ) {
        fun parse(value: String): ParsedContactInvite? =
            parseUri(value)
                ?.rawQuery
                ?.let(::parseQuery)
                ?.let(::toParsedInvite)

        private fun parseUri(value: String): URI? =
            try {
                URI(value).takeIf(::isInviteUri)
            } catch (failure: URISyntaxException) {
                null
            } catch (failure: IllegalArgumentException) {
                null
            }

        private fun isInviteUri(uri: URI): Boolean =
            hasInviteOrigin(uri) && hasCanonicalAuthority(uri) && uri.rawFragment == null

        private fun hasInviteOrigin(uri: URI): Boolean =
            uri.scheme == INVITE_SCHEME && uri.host == INVITE_HOST && uri.path == INVITE_PATH

        private fun hasCanonicalAuthority(uri: URI): Boolean = uri.port == -1 && uri.rawUserInfo == null

        private fun toParsedInvite(parameters: Map<String, String>): ParsedContactInvite? =
            parameters
                .takeIf { "g" !in it || it["g"]?.let(::parseGeneration) != null }
                ?.let { validParameters ->
                    validParameters["m"]
                        ?.let(::parseMailboxId)
                        ?.let { mailboxId ->
                            validParameters["d"]
                                ?.let(::decodeDeliveryKey)
                                ?.let { deliveryKey ->
                                    val name =
                                        validParameters["n"]
                                            ?.let(::sanitizeDisplayName)
                                            ?.takeIf(String::isNotBlank)
                                            ?: mailboxId.value.takeLast(FALLBACK_LABEL_LENGTH)
                                    ParsedContactInvite(
                                        mailboxId,
                                        deliveryKey,
                                        name,
                                        validParameters["g"]?.let(::parseGeneration),
                                    )
                                }
                        }
                }

        private fun parseGeneration(value: String): Long? =
            value.takeIf(GENERATION_PATTERN::matches)?.toLongOrNull()?.takeIf { it > 0 }

        private fun parseMailboxId(value: String): MailboxId? =
            MailboxId(value).takeIf { mailboxUuidMapper.toUuid(it) != null }

        private fun decodeDeliveryKey(value: String): ByteArray? =
            value.takeIf(DELIVERY_KEY_PATTERN::matches)?.let(::decodeCanonicalKey)

        private fun decodeCanonicalKey(value: String): ByteArray? =
            try {
                val deliveryKey = Base64.getUrlDecoder().decode(value)
                val canonical =
                    deliveryKey.size == DELIVERY_KEY_BYTES &&
                        Base64.getUrlEncoder().withoutPadding().encodeToString(deliveryKey) == value
                if (canonical) {
                    deliveryKey
                } else {
                    deliveryKey.fill(0)
                    null
                }
            } catch (failure: IllegalArgumentException) {
                null
            }

        private fun parseQuery(query: String): Map<String, String>? {
            val values = linkedMapOf<String, String>()
            var valid = true
            query.split('&').forEach { part ->
                if (valid) {
                    val parameter = parseParameter(part)
                    if (parameter == null) {
                        valid = false
                    } else {
                        val (key, value) = parameter
                        if (isAllowedUniqueParameter(key, values)) {
                            values[key] = value
                        } else {
                            valid = false
                        }
                    }
                }
            }
            return values.takeIf { valid && it.keys.containsAll(REQUIRED_PARAMETERS) }
        }

        private fun parseParameter(part: String): Pair<String, String>? {
            val separator = part.indexOf('=')
            val key = part.takeIf { separator > 0 }?.substring(0, separator)?.let(::decodeQueryComponent)
            val rawValue = part.takeIf { separator > 0 }?.substring(separator + 1)
            val value = rawValue?.let(::decodeQueryComponent)
            return key?.let { parameterKey ->
                value
                    ?.takeIf { parameterKey == "n" || rawValue == it }
                    ?.let { parameterValue -> parameterKey to parameterValue }
            }
        }

        private fun isAllowedUniqueParameter(
            key: String,
            values: Map<String, String>,
        ): Boolean = key in ALLOWED_PARAMETERS && key !in values

        private fun decodeQueryComponent(value: String): String? =
            try {
                URLDecoder.decode(value, StandardCharsets.UTF_8.name())
            } catch (failure: IllegalArgumentException) {
                null
            }

        fun sanitizeDisplayName(value: String): String {
            val result = StringBuilder()
            var index = 0
            var length = 0
            while (index < value.length && length < MAX_DISPLAY_NAME_LENGTH) {
                val codePoint = value.codePointAt(index)
                if (!Character.isISOControl(codePoint)) {
                    result.appendCodePoint(codePoint)
                    length += 1
                }
                index += Character.charCount(codePoint)
            }
            return result.toString().trim()
        }

        private companion object {
            const val INVITE_SCHEME = "valence"
            const val INVITE_HOST = "invite"
            const val INVITE_PATH = "/v1"
            const val DELIVERY_KEY_BYTES = 16
            const val MAX_DISPLAY_NAME_LENGTH = 64
            const val FALLBACK_LABEL_LENGTH = 6
            val DELIVERY_KEY_PATTERN = Regex("[A-Za-z0-9_-]{22}")
            val GENERATION_PATTERN = Regex("[1-9][0-9]*")
            val REQUIRED_PARAMETERS = setOf("m", "d")
            val ALLOWED_PARAMETERS = setOf("m", "d", "n", "g")
        }
    }
