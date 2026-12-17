package com.lnight.valence

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.data.AttachmentFilenameSanitizer
import com.lnight.valence.core.data.ImageSanitizationResult
import com.lnight.valence.core.data.ImageSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.CoroutineContext

@RunWith(AndroidJUnit4::class)
class ImageSanitizerDeviceTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val sanitizer = ImageSanitizer(context, testDispatchers, AttachmentFilenameSanitizer())

    @Test
    fun mirrorsPixelsAndRemovesExifMetadataOnDevice() =
        runBlocking {
            val input = createSourceImage(100, 50, EXIF_ORIENTATION_FLIP_HORIZONTAL)
            var sanitizedFile: File? = null
            try {
                val sanitized = sanitize(input)
                sanitizedFile = sanitized.file
                val bitmap = BitmapFactory.decodeFile(sanitized.file.absolutePath)
                try {
                    val leftPixel = bitmap.getPixel(25, 25)
                    val rightPixel = bitmap.getPixel(75, 25)
                    assertTrue(Color.blue(leftPixel) > Color.red(leftPixel))
                    assertTrue(Color.red(rightPixel) > Color.blue(rightPixel))
                    assertNoExifLocation(sanitized.file)
                } finally {
                    bitmap.recycle()
                }
            } finally {
                sanitizedFile?.delete()
                input.delete()
            }
        }

    @Test
    fun rotatesPixelsAndRemovesOrientationMetadataOnDevice() =
        runBlocking {
            val input = createSourceImage(100, 50, EXIF_ORIENTATION_ROTATE_90)
            var sanitizedFile: File? = null
            try {
                val sanitized = sanitize(input)
                sanitizedFile = sanitized.file
                val bitmap = BitmapFactory.decodeFile(sanitized.file.absolutePath)
                try {
                    assertEquals(50, bitmap.width)
                    assertEquals(100, bitmap.height)
                    val upperPixel = bitmap.getPixel(25, 25)
                    val lowerPixel = bitmap.getPixel(25, 75)
                    assertTrue(Color.red(upperPixel) > Color.blue(upperPixel))
                    assertTrue(Color.blue(lowerPixel) > Color.red(lowerPixel))
                    assertNoExifLocation(sanitized.file)
                } finally {
                    bitmap.recycle()
                }
            } finally {
                sanitizedFile?.delete()
                input.delete()
            }
        }

    private suspend fun sanitize(input: File): ImageSanitizationResult.Success =
        when (
            val result =
                sanitizer.sanitize(
                    inputStream = input.inputStream(),
                    originalFileName = input.name,
                    timestampMillis = 1_700_000_000_000L,
                )
        ) {
            is ImageSanitizationResult.Success -> result
            is ImageSanitizationResult.Failure -> throw AssertionError(result.reason)
        }

    private fun createSourceImage(
        width: Int,
        height: Int,
        orientation: Int,
    ): File {
        val sourceFile = File(context.cacheDir, "orientation-${UUID.randomUUID()}.jpg")
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bitmap.setPixel(x, y, if (x < width / 2) Color.RED else Color.BLUE)
                }
            }
            FileOutputStream(sourceFile).use { output ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, output))
            }
        } finally {
            bitmap.recycle()
        }
        insertExifOrientation(sourceFile, orientation)
        return sourceFile
    }

    private fun assertNoExifLocation(file: File) {
        val jpegBytes = file.readBytes()
        val exifSignature =
            byteArrayOf('E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0)
        assertTrue(
            jpegBytes.indices.none { index ->
                index + exifSignature.size <= jpegBytes.size &&
                    jpegBytes.copyOfRange(index, index + exifSignature.size).contentEquals(exifSignature)
            },
        )
    }

    private fun insertExifOrientation(
        file: File,
        orientation: Int,
    ) {
        val jpegBytes = file.readBytes()
        assertEquals(0xff, jpegBytes[0].toInt() and 0xff)
        assertEquals(0xd8, jpegBytes[1].toInt() and 0xff)
        val exifPayload =
            byteArrayOf(
                'E'.code.toByte(),
                'x'.code.toByte(),
                'i'.code.toByte(),
                'f'.code.toByte(),
                0,
                0,
                'I'.code.toByte(),
                'I'.code.toByte(),
                0x2a,
                0,
                8,
                0,
                0,
                0,
                1,
                0,
                0x12,
                0x01,
                3,
                0,
                1,
                0,
                0,
                0,
                orientation.toByte(),
                0,
                0,
                0,
                0,
                0,
                0,
                0,
            )
        val segmentLength = exifPayload.size + JPEG_LENGTH_FIELD_SIZE
        val app1Segment =
            byteArrayOf(
                0xff.toByte(),
                0xe1.toByte(),
                (segmentLength shr 8).toByte(),
                segmentLength.toByte(),
            ) + exifPayload
        FileOutputStream(file).use { output ->
            output.write(jpegBytes, 0, JPEG_START_BYTES)
            output.write(app1Segment)
            output.write(jpegBytes, JPEG_START_BYTES, jpegBytes.size - JPEG_START_BYTES)
        }
    }

    private companion object {
        const val JPEG_START_BYTES = 2
        const val JPEG_LENGTH_FIELD_SIZE = 2
        const val EXIF_ORIENTATION_FLIP_HORIZONTAL = 2
        const val EXIF_ORIENTATION_ROTATE_90 = 6

        val testDispatchers =
            object : DispatcherProvider {
                override val main: CoroutineContext = Dispatchers.Unconfined
                override val io: CoroutineContext = Dispatchers.Unconfined
                override val default: CoroutineContext = Dispatchers.Unconfined
            }
    }
}
