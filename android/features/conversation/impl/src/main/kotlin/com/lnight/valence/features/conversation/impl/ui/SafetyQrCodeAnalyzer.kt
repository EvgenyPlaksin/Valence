package com.lnight.valence.features.conversation.impl.ui

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer

internal class SafetyQrCodeAnalyzer(
    private val onQrCodeDetected: (String) -> Unit,
) : ImageAnalysis.Analyzer {
    private val reader =
        MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true,
                ),
            )
        }

    override fun analyze(image: ImageProxy) {
        try {
            val plane = image.planes.firstOrNull() ?: return
            val width = image.width
            val height = image.height
            val sourceBytes = ByteArray(width * height)
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            for (row in 0 until height) {
                for (column in 0 until width) {
                    sourceBytes[row * width + column] =
                        buffer.get(row * rowStride + column * pixelStride)
                }
            }
            val source =
                PlanarYUVLuminanceSource(
                    sourceBytes,
                    width,
                    height,
                    0,
                    0,
                    width,
                    height,
                    false,
                )
            val result =
                reader.decodeWithState(
                    BinaryBitmap(HybridBinarizer(source)),
                )
            onQrCodeDetected(result.text)
        } catch (_: ReaderException) {
            reader.reset()
        } finally {
            image.close()
        }
    }
}
