@file:Suppress("MagicNumber")

package com.lnight.valence

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherMonochromeIconTest {
    @Test
    fun monochromeMarkUsesOutlinedFormsWithinTheIconSafeArea() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val icon = requireNotNull(context.getDrawable(R.drawable.ic_launcher_monochrome))
        val bitmap = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, bitmap.width, bitmap.height)
        icon.draw(Canvas(bitmap))

        icon.setTint(Color.rgb(39, 54, 91))
        val preview = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(preview)
        canvas.drawCircle(
            bitmap.width / 2f,
            bitmap.height / 2f,
            bitmap.width / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(232, 232, 255) },
        )
        icon.draw(canvas)
        File(System.getProperty("java.io.tmpdir"), "valence-launcher-monochrome-preview.png").outputStream().use {
            check(preview.compress(Bitmap.CompressFormat.PNG, 100, it))
        }

        val bounds = alphaBounds(bitmap)
        assertTrue(bounds.width() > 0 && bounds.height() > 0)
        assertTrue(bounds.left >= 48 && bounds.top >= 48 && bounds.right <= 384 && bounds.bottom <= 384)
        assertTrue("bounds=$bounds", abs((bounds.left + bounds.right) / 2f - bitmap.width / 2f) <= 5f)
        assertTrue("bounds=$bounds", abs((bounds.top + bounds.bottom) / 2f - bitmap.height / 2f) <= 5f)
        assertEquals(0, bitmap.getPixel(181, 212).ushr(24))
        assertEquals(0, bitmap.getPixel(251, 212).ushr(24))
    }

    @Test
    fun normalLauncherMarkUsesTertiaryAtTheOverlap() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val icon = requireNotNull(context.getDrawable(R.drawable.ic_launcher_foreground))
        val bitmap = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, bitmap.width, bitmap.height)
        icon.draw(Canvas(bitmap))

        assertEquals(Color.rgb(159, 154, 233), bitmap.getPixel(216, 216))
        writePreview(bitmap, Color.rgb(21, 19, 43), "valence-launcher-normal-preview.png")
    }

    private fun alphaBounds(bitmap: Bitmap): Rect {
        var left = bitmap.width
        var top = bitmap.height
        var right = 0
        var bottom = 0
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (bitmap.getPixel(x, y).ushr(24) >= 128) {
                    left = minOf(left, x)
                    top = minOf(top, y)
                    right = maxOf(right, x)
                    bottom = maxOf(bottom, y)
                }
            }
        }
        return Rect(left, top, right, bottom)
    }

    private fun writePreview(
        bitmap: Bitmap,
        backgroundColor: Int,
        fileName: String,
    ) {
        val preview = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(preview)
        canvas.drawCircle(
            bitmap.width / 2f,
            bitmap.height / 2f,
            bitmap.width / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = backgroundColor },
        )
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        File(System.getProperty("java.io.tmpdir"), fileName).outputStream().use {
            check(preview.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
