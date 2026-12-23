package com.lnight.valence.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.CoroutineContext

@RunWith(RobolectricTestRunner::class)
class ImagePreviewGeneratorTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val imageSanitizer =
        ImageSanitizer(
            context,
            testDispatchers,
            AttachmentFilenameSanitizer(),
        )
    private val generator = ImagePreviewGenerator(imageSanitizer)

    @Test
    fun previewResizesLargeImagesWithoutSamplingBelowTheRequestedEdge() {
        val source = File(context.cacheDir, "preview-generator-source.jpg")
        val bitmap = Bitmap.createBitmap(3_000, 1_500, Bitmap.Config.ARGB_8888)
        FileOutputStream(source).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        bitmap.recycle()

        val preview = generator.generate(source.absolutePath, 2_048, 92)
        val decoded = preview?.let { BitmapFactory.decodeStream(ByteArrayInputStream(it)) }

        assertNotNull(decoded)
        assertEquals(2_048, decoded?.width)
        assertEquals(1_024, decoded?.height)
        assertTrue(source.delete())
        decoded?.recycle()
    }

    private companion object {
        val testDispatchers =
            object : com.lnight.valence.core.common.DispatcherProvider {
                override val main: CoroutineContext = Dispatchers.Unconfined
                override val io: CoroutineContext = Dispatchers.Unconfined
                override val default: CoroutineContext = Dispatchers.Unconfined
            }
    }
}
