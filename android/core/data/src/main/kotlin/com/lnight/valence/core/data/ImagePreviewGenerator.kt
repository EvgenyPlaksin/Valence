package com.lnight.valence.core.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject

internal class ImagePreviewGenerator
    @Inject
    constructor(
        private val imageSanitizer: ImageSanitizer,
    ) {
        fun generate(
            path: String,
            maxDimension: Int,
            quality: Int,
        ): ByteArray? {
            val bitmap = decodeSampledBitmap(path, maxDimension)
            var preview: ByteArray? = null
            if (bitmap != null) {
                preview = encodeOrientedPreview(path, bitmap, maxDimension, quality)
            }
            return preview
        }

        private fun decodeSampledBitmap(
            path: String,
            maxDimension: Int,
        ): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            return if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                null
            } else {
                val sampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
                BitmapFactory.decodeFile(
                    path,
                    BitmapFactory.Options().apply { inSampleSize = sampleSize },
                )
            }
        }

        private fun sampleSize(
            width: Int,
            height: Int,
            maxDimension: Int,
        ): Int {
            var value = 1
            while (
                maxOf(width / (value * SAMPLE_SIZE_FACTOR), height / (value * SAMPLE_SIZE_FACTOR)) >=
                maxDimension * MIN_SAMPLED_EDGE_RATIO
            ) {
                value *= SAMPLE_SIZE_FACTOR
            }
            return value
        }

        private fun encodeOrientedPreview(
            path: String,
            bitmap: Bitmap,
            maxDimension: Int,
            quality: Int,
        ): ByteArray? {
            var oriented: Bitmap? = null
            var resized: Bitmap? = null
            val bytes =
                try {
                    val normalized = normalizeBitmap(path, bitmap)
                    oriented = normalized.takeIf { it !== bitmap }
                    val preview = resizeBitmap(normalized, maxDimension)
                    resized = preview.takeIf { it !== normalized }
                    compressPreview(preview, quality)
                } catch (failure: IOException) {
                    Log.w(TAG, "Unable to generate image preview (${failure.javaClass.simpleName})")
                    null
                } catch (failure: IllegalArgumentException) {
                    Log.w(TAG, "Unable to generate image preview (${failure.javaClass.simpleName})")
                    null
                } finally {
                    val resizedBitmap = resized
                    val orientedBitmap = oriented
                    if (resizedBitmap != null && resizedBitmap !== orientedBitmap) resizedBitmap.recycle()
                    if (orientedBitmap != null && orientedBitmap !== bitmap) orientedBitmap.recycle()
                    bitmap.recycle()
                }
            return bytes
        }

        private fun normalizeBitmap(
            path: String,
            bitmap: Bitmap,
        ): Bitmap {
            val orientation =
                ExifInterface(path).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_UNDEFINED,
                )
            val matrix = imageSanitizer.orientationMatrix(orientation)
            return if (matrix.isIdentity) {
                bitmap
            } else {
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        }

        private fun resizeBitmap(
            bitmap: Bitmap,
            maxDimension: Int,
        ): Bitmap =
            if (maxOf(bitmap.width, bitmap.height) > maxDimension) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    previewWidth(bitmap.width, bitmap.height, maxDimension),
                    previewHeight(bitmap.width, bitmap.height, maxDimension),
                    true,
                )
            } else {
                bitmap
            }

        private fun compressPreview(
            bitmap: Bitmap,
            quality: Int,
        ): ByteArray? =
            ByteArrayOutputStream().use { output ->
                output.takeIf { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output) }?.toByteArray()
            }

        private fun previewWidth(
            width: Int,
            height: Int,
            maxDimension: Int,
        ): Int = if (width >= height) maxDimension else (width * maxDimension / height).coerceAtLeast(1)

        private fun previewHeight(
            width: Int,
            height: Int,
            maxDimension: Int,
        ): Int = if (height > width) maxDimension else (height * maxDimension / width).coerceAtLeast(1)

        private companion object {
            const val TAG = "AttachmentPreview"
            const val SAMPLE_SIZE_FACTOR = 2
            const val MIN_SAMPLED_EDGE_RATIO = 0.75f
        }
    }
