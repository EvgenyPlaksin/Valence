package com.lnight.valence.core.data

import android.content.ContentResolver
import android.content.Context
import android.database.SQLException
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.AttachmentCipher
import com.lnight.valence.core.crypto.CryptoFailure
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.database.AttachmentTransferState
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.StoredAttachment
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentState
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ImageSendMode
import com.lnight.valence.core.model.StagedAttachment
import com.lnight.valence.core.model.UploadedAttachment
import com.lnight.valence.core.network.http.BlobApi
import com.lnight.valence.core.network.http.BlobApiException
import com.lnight.valence.core.network.http.BlobApiFailure
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class AttachmentTransferRepositoryImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val cipher: AttachmentCipher,
        private val blobApi: BlobApi,
        private val imageSanitizer: ImageSanitizer,
        private val imagePreviewGenerator: ImagePreviewGenerator,
        private val filenameSanitizer: AttachmentFilenameSanitizer,
        private val databaseProvider: ValenceDatabaseProvider,
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : AttachmentTransferRepository {
        override fun observeConversation(conversationId: ConversationId): Flow<List<AttachmentPresentation>> =
            flow {
                val database = openDatabase().getOrElse { throw it }
                emitAll(
                    database.attachmentStore.observeForConversation(conversationId).map { attachments ->
                        attachments.map(::toPresentation)
                    },
                )
            }.flowOn(dispatchers.io)

        override suspend fun stageSource(uri: String): Result<StagedAttachment> =
            withContext(dispatchers.io) {
                val staging = stagingDirectory()
                if (!staging.mkdirs() && !staging.isDirectory) {
                    return@withContext Result.failure(IOException("Attachment staging directory is unavailable"))
                }
                val staged =
                    try {
                        Files.createTempFile(staging.toPath(), IMPORT_PREFIX, IMPORT_SUFFIX).toFile()
                    } catch (failure: IOException) {
                        return@withContext Result.failure(failure)
                    }
                try {
                    val contentUri = Uri.parse(uri)
                    val fileName = queryDisplayName(context.contentResolver, contentUri)
                    val contentType = context.contentResolver.getType(contentUri) ?: DEFAULT_CONTENT_TYPE
                    val input =
                        context.contentResolver.openInputStream(contentUri)
                            ?: throw IOException("Attachment source could not be opened")
                    input.use { source ->
                        staged.outputStream().use { target ->
                            copyWithLimit(source, target, MAX_PLAINTEXT_BYTES)
                        }
                    }
                    val previewBytes =
                        if (contentType.startsWith(IMAGE_CONTENT_TYPE_PREFIX)) {
                            imagePreviewGenerator.generate(
                                staged.absolutePath,
                                MAX_PENDING_IMAGE_PREVIEW_DIMENSION,
                                PENDING_PREVIEW_JPEG_QUALITY,
                            )
                                ?: throw IOException("Image preview could not be created")
                        } else {
                            null
                        }
                    Result.success(StagedAttachment(staged.absolutePath, fileName, contentType, previewBytes))
                } catch (failure: IOException) {
                    staged.delete()
                    logAttachmentFailure("source-stage", failure)
                    Result.failure(failure)
                } catch (failure: SecurityException) {
                    staged.delete()
                    logAttachmentFailure("source-access", failure)
                    Result.failure(failure)
                } catch (failure: IllegalArgumentException) {
                    staged.delete()
                    val invalidSource = IOException("Attachment source is invalid", failure)
                    logAttachmentFailure("source-uri", invalidSource)
                    Result.failure(invalidSource)
                }
            }

        override suspend fun upload(
            sourcePath: String,
            fileName: String?,
            contentType: String,
            durationMs: Long?,
            waveform: List<Int>?,
            imageSendMode: ImageSendMode,
        ): Result<UploadedAttachment> =
            withContext(dispatchers.io) {
                uploadStagedFile(sourcePath, fileName, contentType, durationMs, waveform, imageSendMode)
            }

        override suspend fun loadImageForViewer(localPath: String): Result<ByteArray> =
            withContext(dispatchers.io) {
                try {
                    val file = validatedFile(localPath, attachmentsDirectory(), stagingDirectory())
                    val isStagedImage = file.isInside(stagingDirectory())
                    val bytes =
                        imagePreviewGenerator.generate(
                            file.absolutePath,
                            if (isStagedImage) MAX_PENDING_IMAGE_PREVIEW_DIMENSION else MAX_VIEWER_IMAGE_DIMENSION,
                            if (isStagedImage) PENDING_PREVIEW_JPEG_QUALITY else VIEWER_JPEG_QUALITY,
                        )
                            ?: return@withContext Result.failure(IOException("Image could not be decoded"))
                    Result.success(bytes)
                } catch (failure: IOException) {
                    Result.failure(failure)
                } catch (failure: SecurityException) {
                    Result.failure(failure)
                }
            }

        override suspend fun downloadPending(): Result<Unit> =
            withContext(dispatchers.io) {
                val database = openDatabase().getOrElse { return@withContext Result.failure(it) }
                val stagingDirectory = stagingDirectory()
                if (!stagingDirectory.mkdirs() && !stagingDirectory.isDirectory) {
                    return@withContext Result.failure(IOException("Attachment staging directory is unavailable"))
                }
                val attachments = database.attachmentStore.getPendingDownloads(DOWNLOAD_BATCH_SIZE)
                for (attachment in attachments) {
                    val result = downloadOne(database, attachment, stagingDirectory)
                    if (result.isFailure) return@withContext result
                }
                Result.success(Unit)
            }

        override suspend fun copyForExternalUse(localPath: String): Result<String> =
            withContext(dispatchers.io) {
                var copy: File? = null
                var completed = false
                try {
                    val source = validatedFile(localPath, attachmentsDirectory())
                    val shareDirectory = File(context.cacheDir, SHARE_DIRECTORY)
                    if (!shareDirectory.mkdirs() && !shareDirectory.isDirectory) {
                        return@withContext Result.failure(IOException("Attachment share directory is unavailable"))
                    }
                    val stagedCopy =
                        Files.createTempFile(shareDirectory.toPath(), SHARE_PREFIX, SHARE_SUFFIX).toFile()
                    copy = stagedCopy
                    source.inputStream().use { input ->
                        stagedCopy.outputStream().use { output -> copyWithLimit(input, output, MAX_CIPHERTEXT_BYTES) }
                    }
                    completed = true
                    Result.success(stagedCopy.absolutePath)
                } catch (failure: IOException) {
                    Result.failure(failure)
                } catch (failure: SecurityException) {
                    Result.failure(failure)
                } finally {
                    if (!completed) copy?.delete()
                }
            }

        override suspend fun deleteStagedFile(filePath: String) {
            withContext(dispatchers.io) { deletePrivateFile(filePath, stagingDirectory()) }
        }

        override suspend fun deleteTemporarySource(filePath: String) {
            withContext(dispatchers.io) {
                deletePrivateFile(filePath, File(context.cacheDir, CAMERA_DIRECTORY))
            }
        }

        override suspend fun deleteCachedFile(filePath: String) {
            withContext(dispatchers.io) { deletePrivateFile(filePath, attachmentsDirectory()) }
        }

        @Suppress("ReturnCount")
        private suspend fun uploadStagedFile(
            sourcePath: String,
            fileName: String?,
            contentType: String,
            durationMs: Long?,
            waveform: List<Int>?,
            imageSendMode: ImageSendMode,
        ): Result<UploadedAttachment> {
            val source = File(sourcePath)
            val validationFailure = validateUpload(source, contentType, durationMs, waveform)
            if (validationFailure != null) {
                logAttachmentFailure("validation", validationFailure)
                return Result.failure(validationFailure)
            }
            val directory = stagingDirectory()
            if (!directory.mkdirs() && !directory.isDirectory) {
                val failure = IOException("Attachment staging directory is unavailable")
                logAttachmentFailure("staging-directory", failure)
                return Result.failure(failure)
            }
            var prepared: PreparedAttachment? = null
            var ciphertext: File? = null
            return try {
                prepared = prepareAttachment(source, fileName, contentType, directory, imageSendMode)
                ciphertext =
                    Files.createTempFile(directory.toPath(), ENCRYPTED_PREFIX, ENCRYPTED_SUFFIX).toFile()
                encryptAndUpload(prepared, ciphertext, durationMs, waveform)
            } catch (failure: IOException) {
                logAttachmentFailure("prepare-or-upload", failure)
                Result.failure(failure)
            } catch (failure: SecurityException) {
                logAttachmentFailure("prepare-or-upload", failure)
                Result.failure(failure)
            } finally {
                prepared?.file?.delete()
                ciphertext?.delete()
            }
        }

        private fun validateUpload(
            source: File,
            contentType: String,
            durationMs: Long?,
            waveform: List<Int>?,
        ): IOException? =
            when {
                !contentType.isValidContentType() -> {
                    IOException("Attachment content type is invalid")
                }

                !source.isFile -> {
                    IOException("Attachment source is unavailable")
                }

                source.length() > MAX_PLAINTEXT_BYTES -> {
                    IOException("Attachment exceeds the maximum size")
                }

                durationMs != null && durationMs !in 0..MAX_DURATION_MILLIS -> {
                    IOException("Attachment duration is invalid")
                }

                waveform != null &&
                    (waveform.size > MAX_WAVEFORM_SAMPLES || waveform.any { it !in 0..MAX_WAVEFORM_AMPLITUDE }) -> {
                    IOException("Attachment waveform is invalid")
                }

                else -> {
                    null
                }
            }

        private suspend fun prepareAttachment(
            source: File,
            fileName: String?,
            contentType: String,
            directory: File,
            imageSendMode: ImageSendMode,
        ): PreparedAttachment =
            if (contentType.startsWith(IMAGE_CONTENT_TYPE_PREFIX)) {
                when (
                    val sanitized =
                        imageSanitizer.sanitize(
                            source.inputStream(),
                            fileName ?: source.name,
                            clock.nowMillis(),
                            imageSendMode,
                        )
                ) {
                    is ImageSanitizationResult.Failure -> {
                        throw IOException(sanitized.reason.name)
                    }

                    is ImageSanitizationResult.Success -> {
                        PreparedAttachment(sanitized.file, sanitized.fileName, JPEG_CONTENT_TYPE)
                    }
                }
            } else {
                val staged = Files.createTempFile(directory.toPath(), STAGED_PREFIX, STAGED_SUFFIX).toFile()
                try {
                    source.inputStream().use { input ->
                        staged.outputStream().use { output -> input.copyTo(output, STREAM_BUFFER_BYTES) }
                    }
                    PreparedAttachment(
                        staged,
                        filenameSanitizer.sanitize(
                            fileName ?: source.name,
                            clock.nowMillis(),
                            source.extension.ifBlank { DEFAULT_EXTENSION },
                        ),
                        contentType,
                    )
                } catch (failure: IOException) {
                    staged.delete()
                    throw failure
                }
            }

        private suspend fun encryptAndUpload(
            prepared: PreparedAttachment,
            ciphertext: File,
            durationMs: Long?,
            waveform: List<Int>?,
        ): Result<UploadedAttachment> {
            val durableFile = createDurableFile().getOrElse { return Result.failure(it) }
            var retained = false
            return try {
                prepared.file.inputStream().use { input ->
                    durableFile.outputStream().use { output -> copyWithLimit(input, output, MAX_PLAINTEXT_BYTES) }
                }
                encryptPreparedAndUpload(
                    prepared = prepared,
                    durableFile = durableFile,
                    ciphertext = ciphertext,
                    durationMs = durationMs,
                    waveform = waveform,
                ).also { retained = it.isSuccess }
            } catch (failure: IOException) {
                logAttachmentFailure("encrypt-or-upload", failure)
                Result.failure(failure)
            } finally {
                if (!retained) durableFile.delete()
            }
        }

        private fun createDurableFile(): Result<File> {
            val durableDirectory = attachmentsDirectory()
            if (!durableDirectory.mkdirs() && !durableDirectory.isDirectory) {
                val failure = IOException("Attachment storage directory is unavailable")
                logAttachmentFailure("cache-directory", failure)
                return Result.failure(failure)
            }
            return try {
                Result.success(Files.createTempFile(durableDirectory.toPath(), CACHED_PREFIX, CACHED_SUFFIX).toFile())
            } catch (failure: IOException) {
                logAttachmentFailure("cache-file", failure)
                Result.failure(failure)
            }
        }

        private suspend fun encryptPreparedAndUpload(
            prepared: PreparedAttachment,
            durableFile: File,
            ciphertext: File,
            durationMs: Long?,
            waveform: List<Int>?,
        ): Result<UploadedAttachment> {
            val metadata =
                when (
                    val result =
                        prepared.file.inputStream().use { input ->
                            ciphertext.outputStream().use { output -> cipher.encrypt(input, output) }
                        }
                ) {
                    is CryptoResult.Failure -> {
                        Log.w(TAG, "Attachment encryption failed (${result.reason})")
                        return Result.failure(IOException(result.reason.name))
                    }

                    is CryptoResult.Success -> {
                        result.value
                    }
                }
            return blobApi.uploadBlob(ciphertext).fold(
                onSuccess = { blobId ->
                    Result.success(
                        UploadedAttachment(
                            reference =
                                AttachmentReference(
                                    blobId = blobId,
                                    key = metadata.keyMaterial,
                                    contentType = prepared.contentType,
                                    sizeBytes = metadata.ciphertextSizeBytes,
                                    fileName = prepared.fileName,
                                    digest = metadata.digest,
                                    durationMs = durationMs,
                                    waveform = waveform,
                                ),
                            localPath = durableFile.absolutePath,
                        ),
                    )
                },
                onFailure = {
                    logAttachmentFailure("blob-upload", it)
                    Result.failure(it)
                },
            )
        }

        private fun logAttachmentFailure(
            stage: String,
            failure: Throwable,
        ) {
            val reason =
                if (failure is BlobApiException) {
                    "${failure.failure}:${failure.statusCode ?: "none"}"
                } else {
                    failure.javaClass.simpleName
                }
            Log.w(TAG, "Attachment $stage failed ($reason)")
        }

        private suspend fun downloadOne(
            database: ValenceDatabase,
            attachment: StoredAttachment,
            stagingDirectory: File,
        ): Result<Unit> {
            val digest = attachment.reference.digest
            if (digest.isNullOrBlank()) {
                markFailed(database, attachment.id)
                return Result.success(Unit)
            }
            return downloadWithDigest(database, attachment, digest, stagingDirectory)
        }

        private suspend fun downloadWithDigest(
            database: ValenceDatabase,
            attachment: StoredAttachment,
            digest: String,
            stagingDirectory: File,
        ): Result<Unit> {
            val ciphertext =
                try {
                    Files.createTempFile(stagingDirectory.toPath(), DOWNLOAD_PREFIX, DOWNLOAD_SUFFIX).toFile()
                } catch (failure: IOException) {
                    return Result.failure(failure)
                }
            var decryptedFile: File? = null
            var published = false
            return try {
                val result = downloadAndDecrypt(database, attachment, digest, ciphertext, stagingDirectory)
                if (result.isFailure) {
                    Result.failure(result.exceptionOrNull() ?: IOException("Attachment download failed"))
                } else {
                    decryptedFile = result.getOrNull()
                    published = decryptedFile != null
                    Result.success(Unit)
                }
            } catch (failure: IOException) {
                Result.failure(failure)
            } finally {
                ciphertext.delete()
                if (!published) decryptedFile?.delete()
            }
        }

        private suspend fun downloadAndDecrypt(
            database: ValenceDatabase,
            attachment: StoredAttachment,
            digest: String,
            ciphertext: File,
            stagingDirectory: File,
        ): Result<File?> {
            val download = blobApi.downloadBlob(attachment.reference.blobId, ciphertext)
            if (download.isFailure) return handleDownloadFailure(database, attachment.id, download)
            val decrypted =
                ciphertext.inputStream().use { input ->
                    cipher.decrypt(
                        cipherInputStream = input,
                        keyMaterial = attachment.reference.key,
                        expectedDigest = digest,
                        stagingDirectory = stagingDirectory,
                        attachmentsDirectory = File(context.noBackupFilesDir, ATTACHMENTS_DIRECTORY),
                    )
                }
            return when (decrypted) {
                is CryptoResult.Failure -> {
                    handleDecryptionFailure(database, attachment.id, decrypted)
                }

                is CryptoResult.Success -> {
                    try {
                        database.attachmentStore.updateTransfer(
                            attachment.id,
                            AttachmentTransferState.DOWNLOADED,
                            decrypted.value.absolutePath,
                        )
                    } catch (failure: SQLException) {
                        decrypted.value.delete()
                        throw failure
                    }
                    Result.success(decrypted.value)
                }
            }
        }

        private suspend fun handleDownloadFailure(
            database: ValenceDatabase,
            attachmentId: String,
            download: Result<Unit>,
        ): Result<File?> {
            val failure = download.exceptionOrNull() ?: IOException("Blob download failed")
            return if (failure.isRetryableBlobFailure()) {
                Result.failure(failure)
            } else {
                markFailed(database, attachmentId)
                Result.success(null)
            }
        }

        private suspend fun handleDecryptionFailure(
            database: ValenceDatabase,
            attachmentId: String,
            failure: CryptoResult.Failure,
        ): Result<File?> =
            if (failure.reason == CryptoFailure.StorageFailure) {
                Result.failure(IOException(failure.reason.name))
            } else {
                markFailed(database, attachmentId)
                Result.success(null)
            }

        private suspend fun markFailed(
            database: ValenceDatabase,
            attachmentId: String,
        ) {
            database.attachmentStore.updateTransfer(attachmentId, AttachmentTransferState.FAILED)
        }

        private suspend fun openDatabase(): Result<ValenceDatabase> =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> {
                    Result.success(result.database)
                }

                is DatabaseOpenResult.OpenFailed -> {
                    Result.failure(result.cause)
                }

                DatabaseOpenResult.PassphraseUnavailable -> {
                    Result.failure(IOException("Database passphrase unavailable"))
                }
            }

        private fun stagingDirectory(): File = File(context.noBackupFilesDir, STAGING_DIRECTORY)

        private fun attachmentsDirectory(): File = File(context.noBackupFilesDir, ATTACHMENTS_DIRECTORY)

        private fun toPresentation(attachment: StoredAttachment): AttachmentPresentation =
            AttachmentPresentation(
                id = attachment.id,
                messageId = attachment.messageId,
                blobId = attachment.reference.blobId,
                contentType = attachment.reference.contentType,
                sizeBytes = attachment.reference.sizeBytes,
                fileName = attachment.reference.fileName,
                durationMs = attachment.reference.durationMs,
                waveform = attachment.reference.waveform,
                state = attachment.transferState.toModelState(),
                localPath = attachment.localPath,
                previewBytes =
                    if (attachment.reference.contentType.startsWith(IMAGE_CONTENT_TYPE_PREFIX)) {
                        attachment.localPath?.let {
                            imagePreviewGenerator.generate(it, MAX_PREVIEW_DIMENSION, PREVIEW_JPEG_QUALITY)
                        }
                    } else {
                        null
                    },
            )

        private fun AttachmentTransferState.toModelState(): AttachmentState =
            when (this) {
                AttachmentTransferState.PENDING_UPLOAD -> AttachmentState.PENDING_UPLOAD
                AttachmentTransferState.UPLOADED -> AttachmentState.UPLOADED
                AttachmentTransferState.PENDING_DOWNLOAD -> AttachmentState.PENDING_DOWNLOAD
                AttachmentTransferState.DOWNLOADED -> AttachmentState.DOWNLOADED
                AttachmentTransferState.FAILED -> AttachmentState.FAILED
            }

        private fun queryDisplayName(
            resolver: ContentResolver,
            uri: Uri,
        ): String? =
            resolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index < 0) null else cursor.getString(index)
                }

        private fun copyWithLimit(
            input: java.io.InputStream,
            output: java.io.OutputStream,
            maxBytes: Long,
        ) {
            val buffer = ByteArray(STREAM_BUFFER_BYTES)
            var totalBytes = 0L
            try {
                var read = input.read(buffer)
                while (read >= 0) {
                    if (read > 0) {
                        totalBytes += read
                        if (totalBytes > maxBytes) throw IOException("Attachment exceeds the maximum size")
                        output.write(buffer, 0, read)
                    }
                    read = input.read(buffer)
                }
            } finally {
                buffer.fill(0)
            }
        }

        private fun validatedFile(
            path: String,
            vararg privateDirectories: File,
        ): File {
            val file = File(path).canonicalFile
            val isInsidePrivateDirectory =
                privateDirectories.any { privateDirectory ->
                    val rootPath = privateDirectory.canonicalFile.path + File.separator
                    file.path.startsWith(rootPath)
                }
            if (!isInsidePrivateDirectory || !file.isFile) {
                throw IOException("Attachment file is unavailable")
            }
            return file
        }

        private fun File.isInside(privateDirectory: File): Boolean {
            val rootPath = privateDirectory.canonicalFile.path + File.separator
            return canonicalFile.path.startsWith(rootPath)
        }

        private fun deletePrivateFile(
            path: String,
            privateDirectory: File,
        ) {
            val rootPath = privateDirectory.canonicalFile.path + File.separator
            val file = File(path).canonicalFile
            check(file.path.startsWith(rootPath)) { "Attachment path is outside private storage" }
            if (file.exists()) check(file.isFile && file.delete()) { "Attachment file deletion failed" }
        }

        private fun String.isValidContentType(): Boolean =
            length in MIN_CONTENT_TYPE_LENGTH..MAX_CONTENT_TYPE_LENGTH &&
                CONTENT_TYPE_PATTERN.matches(this)

        private fun Throwable.isRetryableBlobFailure(): Boolean {
            if (this !is BlobApiException) return true
            val status = statusCode
            return failure == BlobApiFailure.TransportFailure || (status != null && status >= HTTP_SERVER_ERROR)
        }

        private data class PreparedAttachment(
            val file: File,
            val fileName: String,
            val contentType: String,
        )

        private companion object {
            const val TAG = "AttachmentTransfer"
            const val STAGING_DIRECTORY = "staging"
            const val ATTACHMENTS_DIRECTORY = "attachments"
            const val SHARE_DIRECTORY = "attachment-share"
            const val CAMERA_DIRECTORY = "attachment-capture"
            const val IMAGE_CONTENT_TYPE_PREFIX = "image/"
            const val JPEG_CONTENT_TYPE = "image/jpeg"
            const val DEFAULT_CONTENT_TYPE = "application/octet-stream"
            const val DEFAULT_EXTENSION = "bin"
            const val IMPORT_PREFIX = "attachment-import-"
            const val IMPORT_SUFFIX = ".tmp"
            const val STAGED_PREFIX = "attachment-stage-"
            const val STAGED_SUFFIX = ".tmp"
            const val ENCRYPTED_PREFIX = "attachment-ciphertext-"
            const val ENCRYPTED_SUFFIX = ".bin"
            const val DOWNLOAD_PREFIX = "attachment-download-"
            const val DOWNLOAD_SUFFIX = ".bin"
            const val CACHED_PREFIX = "attachment-cache-"
            const val CACHED_SUFFIX = ".bin"
            const val SHARE_PREFIX = "attachment-share-"
            const val SHARE_SUFFIX = ".bin"
            const val MAX_PLAINTEXT_BYTES = 26_214_384L
            const val MAX_CIPHERTEXT_BYTES = 26_214_400L
            const val MAX_DURATION_MILLIS = 86_400_000L
            const val MAX_WAVEFORM_SAMPLES = 100
            const val MAX_WAVEFORM_AMPLITUDE = 100
            const val MIN_CONTENT_TYPE_LENGTH = 3
            const val MAX_CONTENT_TYPE_LENGTH = 128
            const val STREAM_BUFFER_BYTES = 8_192
            const val DOWNLOAD_BATCH_SIZE = 25
            const val MAX_PREVIEW_DIMENSION = 560
            const val MAX_PENDING_IMAGE_PREVIEW_DIMENSION = 2_048
            const val MAX_VIEWER_IMAGE_DIMENSION = 4_096
            const val PREVIEW_JPEG_QUALITY = 80
            const val PENDING_PREVIEW_JPEG_QUALITY = 92
            const val VIEWER_JPEG_QUALITY = 95
            const val HTTP_SERVER_ERROR = 500
            const val STORAGE_FAILURE = "StorageFailure"
            val CONTENT_TYPE_PATTERN = Regex("[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+-]+")
        }
    }
