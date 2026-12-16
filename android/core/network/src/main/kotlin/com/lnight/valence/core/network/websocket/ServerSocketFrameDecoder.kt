package com.lnight.valence.core.network.websocket

import com.lnight.valence.protocol.ProtocolJson
import com.lnight.valence.protocol.ProtocolVersion
import com.lnight.valence.protocol.frame.ErrorFrame
import com.lnight.valence.protocol.frame.MessageDeliverFrame
import com.lnight.valence.protocol.frame.ServerFrame
import com.lnight.valence.protocol.frame.SyncCaughtUpFrame
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64

internal sealed interface FrameDecodeResult {
    data class Decoded(
        val event: ServerSocketEvent?,
    ) : FrameDecodeResult

    data object Invalid : FrameDecodeResult
}

internal class ServerSocketFrameDecoder {
    @Suppress("ReturnCount")
    fun decode(text: String): FrameDecodeResult {
        if (text.toByteArray(Charsets.UTF_8).size > MAX_SERVER_FRAME_BYTES) {
            return FrameDecodeResult.Invalid
        }
        val raw =
            try {
                ProtocolJson.json.parseToJsonElement(text)
            } catch (_: SerializationException) {
                return FrameDecodeResult.Invalid
            }
        val objectValue = raw as? JsonObject ?: return FrameDecodeResult.Invalid
        val type =
            (objectValue["type"] as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
                ?: return FrameDecodeResult.Invalid
        if (type != "message.deliver" && type != "error" && type != "sync.caught_up") {
            return try {
                ProtocolJson.decodeServerFrame(text)
                FrameDecodeResult.Decoded(null)
            } catch (_: SerializationException) {
                FrameDecodeResult.Invalid
            }
        }
        if (!isSupportedVersion(objectValue["v"])) return FrameDecodeResult.Invalid
        return try {
            decodeFrame(ProtocolJson.decodeServerFrame(text), objectValue)
        } catch (_: SerializationException) {
            FrameDecodeResult.Invalid
        }
    }

    private fun decodeFrame(
        frame: ServerFrame,
        objectValue: JsonObject,
    ): FrameDecodeResult =
        when (frame) {
            is MessageDeliverFrame -> {
                decodeDelivery(frame)
            }

            is ErrorFrame -> {
                FrameDecodeResult.Decoded(
                    ServerSocketEvent.Error(
                        code = (objectValue["code"] as? JsonPrimitive)?.content ?: "UNKNOWN",
                        retryAfterMillis = frame.retryAfterMs?.takeIf { it >= 0 },
                    ),
                )
            }

            is SyncCaughtUpFrame -> {
                FrameDecodeResult.Decoded(ServerSocketEvent.SyncCaughtUp)
            }

            is ServerFrame.Unknown -> {
                FrameDecodeResult.Decoded(null)
            }
        }

    @Suppress("ReturnCount")
    private fun decodeDelivery(frame: MessageDeliverFrame): FrameDecodeResult {
        if (frame.serverSeq < 1 || frame.serverTs < 0) return FrameDecodeResult.Invalid
        val envelope =
            try {
                Base64.getUrlDecoder().decode(frame.envelope)
            } catch (_: IllegalArgumentException) {
                return FrameDecodeResult.Invalid
            }
        if (envelope.isEmpty() || envelope.size > MAX_ENVELOPE_BYTES) {
            envelope.fill(0)
            return FrameDecodeResult.Invalid
        }
        return FrameDecodeResult.Decoded(
            ServerSocketEvent.Delivery(frame.serverSeq, frame.serverTs, envelope),
        )
    }

    @Suppress("ReturnCount")
    private fun isSupportedVersion(value: JsonElement?): Boolean {
        val primitive = value as? JsonPrimitive ?: return false
        if (primitive.isString) return false
        return primitive.intOrNull in MIN_PROTOCOL_VERSION..MAX_PROTOCOL_VERSION
    }

    private companion object {
        const val MAX_SERVER_FRAME_BYTES = 100_000
        const val MAX_ENVELOPE_BYTES = 65_536
        const val MIN_PROTOCOL_VERSION = 1
        val MAX_PROTOCOL_VERSION = ProtocolVersion.CURRENT
    }
}
