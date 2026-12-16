package com.lnight.valence.protocol.plaintext

import com.lnight.valence.protocol.ProtocolJson
import com.lnight.valence.protocol.ProtocolVersion
import kotlinx.serialization.SerializationException
import java.util.Base64

object PlaintextCodec {
    private const val BUCKET_SIZE_BYTES = 256
    private const val BUCKET_ROUND_UP_OFFSET = 255
    private const val DELIVERY_KEY_BYTES = 16
    private const val DELIVERY_KEY_BASE64_LENGTH = 22
    private const val MAX_DISPLAY_NAME_CODE_POINTS = 64
    private const val MAX_RECEIPT_MESSAGE_IDS = 100
    private const val MAX_RECEIPT_MESSAGE_ID_LENGTH = 128
    private const val SHA256_DIGEST_BYTES = 32
    private const val SHA256_DIGEST_BASE64_LENGTH = 43
    private const val MAX_ATTACHMENT_SIZE_BYTES = 26_214_400L
    private const val MAX_ATTACHMENT_DURATION_MILLIS = 86_400_000L
    private const val MAX_WAVEFORM_SAMPLES = 100
    private const val MAX_WAVEFORM_SAMPLE_VALUE = 100
    private val validKinds = setOf("text", "attachment", "system", "control")

    fun encode(payload: PlaintextPayload): ByteArray {
        validate(payload)
        val emptyPadPayload = payload.copy(padding = "")
        val emptyPadJson = ProtocolJson.json.encodeToString(PlaintextPayload.serializer(), emptyPadPayload)
        val emptyPadBytes = emptyPadJson.encodeToByteArray()
        val target =
            maxOf(
                BUCKET_SIZE_BYTES,
                ((emptyPadBytes.size + BUCKET_ROUND_UP_OFFSET) / BUCKET_SIZE_BYTES) * BUCKET_SIZE_BYTES,
            )
        val padChars = target - emptyPadBytes.size
        val paddedPayload = payload.copy(padding = "0".repeat(padChars))
        val bytes = ProtocolJson.json.encodeToString(PlaintextPayload.serializer(), paddedPayload).encodeToByteArray()
        check(bytes.size % BUCKET_SIZE_BYTES == 0) {
            "Encoded plaintext must be a multiple of $BUCKET_SIZE_BYTES bytes, got ${bytes.size}"
        }
        return bytes
    }

    fun decode(bytes: ByteArray): PlaintextPayload {
        val jsonText = bytes.decodeToString()
        val payload = ProtocolJson.json.decodeFromString(PlaintextPayload.serializer(), jsonText)
        validate(payload)
        return payload.copy(padding = null)
    }

    private fun validate(payload: PlaintextPayload) {
        val reason =
            when {
                !ProtocolVersion.isSupported(payload.v) -> "Unsupported protocol version: ${payload.v}"
                payload.kind !in validKinds -> "Invalid message kind: ${payload.kind}"
                payload.messageId.isBlank() -> "Blank messageId"
                payload.sentAt <= 0 -> "Invalid sentAt: ${payload.sentAt}"
                else -> payload.kindValidationReason()
            }
        if (reason != null) {
            throw SerializationException(reason)
        }
    }

    private fun PlaintextPayload.kindValidationReason(): String? =
        if (kind == "control") {
            controlValidationReason()
        } else {
            when {
                control != null -> "Non-control payload cannot have control data"
                conversationId.isNullOrBlank() -> "Blank conversationId"
                senderProfile?.isValid() == false -> "Invalid sender profile"
                attachments.any { !it.isValid() } -> "Invalid attachment reference"
                else -> null
            }
        }

    private fun AttachmentRef.isValid(): Boolean =
        sizeBytes in 0L..MAX_ATTACHMENT_SIZE_BYTES &&
            (digest == null || digest.isCanonicalSha256Digest()) &&
            (durationMs == null || durationMs in 0L..MAX_ATTACHMENT_DURATION_MILLIS) &&
            (
                waveform == null ||
                    (
                        waveform.size <= MAX_WAVEFORM_SAMPLES &&
                            waveform.all { it in 0..MAX_WAVEFORM_SAMPLE_VALUE }
                    )
            )

    private fun PlaintextPayload.controlValidationReason(): String? =
        when {
            v < 2 -> "Control payload requires version 2 or later"
            senderProfile != null -> "Control payload cannot have a sender profile"
            conversationId != null -> "Control payload cannot have a conversationId"
            body != null -> "Control payload cannot have a body"
            replyTo != null -> "Control payload cannot have a replyTo"
            attachments.isNotEmpty() -> "Control payload cannot have attachments"
            control == null -> "Control payload is missing control data"
            control.isValid().not() -> "Invalid control payload"
            else -> null
        }

    private fun SenderProfile.isValid(): Boolean =
        (displayName == null || displayName.isValid()) &&
            when {
                deliveryKey == null && deliveryKeyGeneration == null -> {
                    true
                }

                deliveryKey != null && deliveryKeyGeneration != null -> {
                    deliveryKey.isCanonicalDeliveryKey() && deliveryKeyGeneration >= 1
                }

                else -> {
                    false
                }
            }

    private fun String.isValid(): Boolean {
        var valid = codePointCount(0, length) <= MAX_DISPLAY_NAME_CODE_POINTS
        var index = 0
        while (index < length && valid) {
            val codePoint = codePointAt(index)
            valid = !Character.isISOControl(codePoint)
            index += Character.charCount(codePoint)
        }
        return valid
    }

    private fun PlaintextControl.isValid(): Boolean =
        when (this) {
            is DeliveryKeyRotationControl -> {
                deliveryKey.isCanonicalDeliveryKey() && generation >= 1
            }

            is DeliveryReceiptControl -> {
                messageIds.size in 1..MAX_RECEIPT_MESSAGE_IDS &&
                    messageIds.distinct().size == messageIds.size &&
                    messageIds.all { it.isNotBlank() && it.length in 1..MAX_RECEIPT_MESSAGE_ID_LENGTH }
            }
        }

    private fun String.isCanonicalDeliveryKey(): Boolean {
        if (length != DELIVERY_KEY_BASE64_LENGTH) return false
        return try {
            val decoded = Base64.getUrlDecoder().decode(this)
            decoded.size == DELIVERY_KEY_BYTES &&
                Base64.getUrlEncoder().withoutPadding().encodeToString(decoded) == this
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun String.isCanonicalSha256Digest(): Boolean {
        if (length != SHA256_DIGEST_BASE64_LENGTH) return false
        return try {
            val decoded = Base64.getUrlDecoder().decode(this)
            decoded.size == SHA256_DIGEST_BYTES &&
                Base64.getUrlEncoder().withoutPadding().encodeToString(decoded) == this
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}
