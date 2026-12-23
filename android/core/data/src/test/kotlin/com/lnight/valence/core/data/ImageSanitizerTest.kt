package com.lnight.valence.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.ImageSendMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.CoroutineContext

@RunWith(RobolectricTestRunner::class)
class ImageSanitizerTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val sanitizer =
        ImageSanitizer(
            context,
            testDispatchers,
            AttachmentFilenameSanitizer(),
        )

    @Test
    fun `strips exif metadata and normalizes rotated image pixels`() =
        runBlocking {
            val input = File(context.cacheDir, "source-image.jpg")
            val bitmap = Bitmap.createBitmap(2, 3, Bitmap.Config.ARGB_8888)
            FileOutputStream(input).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
            bitmap.recycle()
            ExifInterface(input.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                setAttribute(ExifInterface.TAG_GPS_LATITUDE, "37/1,46/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
                setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "122/1,25/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "W")
                setAttribute(ExifInterface.TAG_MAKE, "Camera make")
                setAttribute(ExifInterface.TAG_MODEL, "Camera model")
                setAttribute(ExifInterface.TAG_DATETIME, "2024:01:02 03:04:05")
                setAttribute(ExifInterface.TAG_SOFTWARE, "Camera software")
                setAttribute(ExifInterface.TAG_BODY_SERIAL_NUMBER, "device-serial")
                saveAttributes()
            }
            val result =
                sanitizer.sanitize(input.inputStream(), "../../private/camera.png", 1_700_000_000_000L)
                    as ImageSanitizationResult.Success
            val cleanedExif = ExifInterface(result.file.absolutePath)
            val cleanedBitmap = BitmapFactory.decodeFile(result.file.absolutePath)

            assertEquals("camera.jpg", result.fileName)
            assertNull(cleanedExif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertNull(cleanedExif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
            assertNull(cleanedExif.getAttribute(ExifInterface.TAG_MAKE))
            assertNull(cleanedExif.getAttribute(ExifInterface.TAG_MODEL))
            assertNull(cleanedExif.getAttribute(ExifInterface.TAG_DATETIME))
            assertNull(cleanedExif.getAttribute(ExifInterface.TAG_SOFTWARE))
            assertNull(cleanedExif.getAttribute(ExifInterface.TAG_BODY_SERIAL_NUMBER))
            assertEquals(
                ExifInterface.ORIENTATION_UNDEFINED,
                cleanedExif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED),
            )
            assertEquals(3, cleanedBitmap.width)
            assertEquals(2, cleanedBitmap.height)
            assertTrue(result.file.delete())
            assertTrue(input.delete())
            cleanedBitmap.recycle()
        }

    @Test
    fun `standard image mode resizes while hd mode preserves dimensions and strips metadata`() =
        runBlocking {
            val input = File(context.cacheDir, "quality-profile-source.jpg")
            val bitmap = Bitmap.createBitmap(2_400, 1_200, Bitmap.Config.ARGB_8888)
            FileOutputStream(input).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
            bitmap.recycle()
            ExifInterface(input.absolutePath).apply {
                setAttribute(ExifInterface.TAG_MAKE, "Camera make")
                setAttribute(ExifInterface.TAG_MODEL, "Camera model")
                setAttribute(ExifInterface.TAG_GPS_LATITUDE, "37/1,46/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
                setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "122/1,25/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "W")
                saveAttributes()
            }

            val standard =
                sanitizer.sanitize(
                    input.inputStream(),
                    "photo.jpg",
                    1_700_000_000_000L,
                    ImageSendMode.Standard,
                ) as ImageSanitizationResult.Success
            val highDefinition =
                sanitizer.sanitize(
                    input.inputStream(),
                    "photo.jpg",
                    1_700_000_000_000L,
                    ImageSendMode.HighDefinition,
                ) as ImageSanitizationResult.Success
            val standardBitmap = BitmapFactory.decodeFile(standard.file.absolutePath)
            val highDefinitionBitmap = BitmapFactory.decodeFile(highDefinition.file.absolutePath)

            assertEquals(2_048, standardBitmap.width)
            assertEquals(1_024, standardBitmap.height)
            assertEquals(2_400, highDefinitionBitmap.width)
            assertEquals(1_200, highDefinitionBitmap.height)
            listOf(standard.file, highDefinition.file).forEach { file ->
                val exif = ExifInterface(file.absolutePath)
                assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
                assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
                assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
                assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
            }

            assertTrue(standard.file.delete())
            assertTrue(highDefinition.file.delete())
            assertTrue(input.delete())
            standardBitmap.recycle()
            highDefinitionBitmap.recycle()
        }

    @Test
    fun `orientation matrix reverses horizontal coordinates`() {
        val matrix = sanitizer.orientationMatrix(ExifInterface.ORIENTATION_FLIP_HORIZONTAL)
        val points = floatArrayOf(25f, 25f, 75f, 25f)

        matrix.mapPoints(points)

        assertEquals(-25f, points[0], 0f)
        assertEquals(25f, points[1], 0f)
        assertEquals(-75f, points[2], 0f)
        assertEquals(25f, points[3], 0f)
    }

    private companion object {
        val testDispatchers =
            object : DispatcherProvider {
                override val main: CoroutineContext = Dispatchers.Unconfined
                override val io: CoroutineContext = Dispatchers.Unconfined
                override val default: CoroutineContext = Dispatchers.Unconfined
            }
    }
}
