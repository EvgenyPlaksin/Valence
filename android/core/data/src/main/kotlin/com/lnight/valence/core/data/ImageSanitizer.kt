package com.lnight.valence.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.lnight.valence.core.common.DispatcherProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import javax.inject.Inject

class ImageSanitizer
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dispatchers: DispatcherProvider,
        private val filenameSanitizer: AttachmentFilenameSanitizer,
    ) {
        @Suppress("CyclomaticComplexMethod", "LongMethod", "SwallowedException")
        suspend fun sanitize(
            inputStream: InputStream,
            originalFileName: String?,
            timestampMillis: Long,
        ): ImageSanitizationResult =
            withContext(dispatchers.io) {
                val stagingDirectory = File(context.noBackupFilesDir, STAGING_DIRECTORY)
                if (!stagingDirectory.mkdirs() && !stagingDirectory.isDirectory) {
                    return@withContext ImageSanitizationResult.Failure(ImageSanitizationFailure.StorageFailure)
                }
                val sourceFile =
                    try {
                        Files.createTempFile(stagingDirectory.toPath(), INPUT_PREFIX, INPUT_SUFFIX).toFile()
                    } catch (failure: IOException) {
                        return@withContext ImageSanitizationResult.Failure(ImageSanitizationFailure.StorageFailure)
                    }
                var bitmap: Bitmap? = null
                var orientedBitmap: Bitmap? = null
                var outputFile: File? = null
                var keepOutput = false
                try {
                    sourceFile.outputStream().use { output ->
                        inputStream.use { source -> source.copyTo(output, STREAM_BUFFER_BYTES) }
                    }
                    val orientation =
                        ExifInterface(sourceFile.absolutePath).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_UNDEFINED,
                        )
                    val decodedBitmap =
                        BitmapFactory.decodeFile(sourceFile.absolutePath)
                            ?: return@withContext ImageSanitizationResult.Failure(
                                ImageSanitizationFailure.UnsupportedImage,
                            )
                    bitmap = decodedBitmap
                    val matrix = orientationMatrix(orientation)
                    val normalizedBitmap =
                        if (matrix.isIdentity) {
                            decodedBitmap
                        } else {
                            Bitmap.createBitmap(
                                decodedBitmap,
                                0,
                                0,
                                decodedBitmap.width,
                                decodedBitmap.height,
                                matrix,
                                true,
                            )
                        }
                    orientedBitmap = normalizedBitmap
                    val sanitizedFile =
                        Files.createTempFile(stagingDirectory.toPath(), OUTPUT_PREFIX, OUTPUT_SUFFIX).toFile()
                    outputFile = sanitizedFile
                    val encoded =
                        sanitizedFile.outputStream().use { output ->
                            normalizedBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
                        }
                    if (!encoded) {
                        return@withContext ImageSanitizationResult.Failure(ImageSanitizationFailure.EncodingFailure)
                    }
                    val sanitizedName = filenameSanitizer.sanitize(originalFileName, timestampMillis, JPEG_EXTENSION)
                    val imageBaseName =
                        sanitizedName.substringBeforeLast('.', sanitizedName).ifBlank {
                            "attachment_$timestampMillis"
                        }
                    val safeFileName = "${imageBaseName.take(
                        MAX_IMAGE_FILE_NAME_LENGTH - JPEG_SUFFIX.length,
                    )}$JPEG_SUFFIX"
                    keepOutput = true
                    ImageSanitizationResult.Success(sanitizedFile, safeFileName)
                } catch (failure: IOException) {
                    outputFile?.delete()
                    ImageSanitizationResult.Failure(ImageSanitizationFailure.StorageFailure)
                } catch (failure: IllegalArgumentException) {
                    outputFile?.delete()
                    ImageSanitizationResult.Failure(ImageSanitizationFailure.UnsupportedImage)
                } finally {
                    if (orientedBitmap != null && orientedBitmap !== bitmap) orientedBitmap.recycle()
                    bitmap?.recycle()
                    if (!keepOutput) outputFile?.delete()
                    sourceFile.delete()
                }
            }

        internal fun orientationMatrix(orientation: Int): Matrix {
            val transform =
                when (orientation) {
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
                        MatrixValues(-1f, 0f, 0f, 1f, 0f, 0f)
                    }

                    ExifInterface.ORIENTATION_ROTATE_180 -> {
                        MatrixValues(-1f, 0f, 0f, -1f, 0f, 0f)
                    }

                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                        MatrixValues(1f, 0f, 0f, -1f, 0f, 0f)
                    }

                    ExifInterface.ORIENTATION_TRANSPOSE -> {
                        MatrixValues(0f, 1f, 1f, 0f, 0f, 0f)
                    }

                    ExifInterface.ORIENTATION_ROTATE_90 -> {
                        MatrixValues(0f, 1f, -1f, 0f, 0f, 0f)
                    }

                    ExifInterface.ORIENTATION_TRANSVERSE -> {
                        MatrixValues(0f, -1f, -1f, 0f, 0f, 0f)
                    }

                    ExifInterface.ORIENTATION_ROTATE_270 -> {
                        MatrixValues(0f, -1f, 1f, 0f, 0f, 0f)
                    }

                    else -> {
                        return Matrix()
                    }
                }
            return Matrix().apply {
                setValues(
                    floatArrayOf(
                        transform.a,
                        transform.c,
                        transform.tx,
                        transform.b,
                        transform.d,
                        transform.ty,
                        0f,
                        0f,
                        1f,
                    ),
                )
            }
        }

        private data class MatrixValues(
            val a: Float,
            val b: Float,
            val c: Float,
            val d: Float,
            val tx: Float,
            val ty: Float,
        )

        private companion object {
            const val STAGING_DIRECTORY = "staging"
            const val INPUT_PREFIX = "image-input-"
            const val INPUT_SUFFIX = ".tmp"
            const val OUTPUT_PREFIX = "image-clean-"
            const val OUTPUT_SUFFIX = ".jpg"
            const val JPEG_EXTENSION = "jpg"
            const val JPEG_SUFFIX = ".jpg"
            const val MAX_IMAGE_FILE_NAME_LENGTH = 64
            const val JPEG_QUALITY = 85
            const val STREAM_BUFFER_BYTES = 8_192
        }
    }

sealed interface ImageSanitizationResult {
    data class Success(
        val file: File,
        val fileName: String,
    ) : ImageSanitizationResult

    data class Failure(
        val reason: ImageSanitizationFailure,
    ) : ImageSanitizationResult
}

enum class ImageSanitizationFailure {
    StorageFailure,
    UnsupportedImage,
    EncodingFailure,
}
