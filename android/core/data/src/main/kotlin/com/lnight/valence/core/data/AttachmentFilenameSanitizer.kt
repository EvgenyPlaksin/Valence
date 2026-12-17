package com.lnight.valence.core.data

import javax.inject.Inject

class AttachmentFilenameSanitizer
    @Inject
    constructor() {
        fun sanitize(
            originalName: String?,
            timestampMillis: Long,
            fallbackExtension: String,
        ): String {
            val baseName =
                originalName
                    ?.substringAfterLast('/')
                    ?.substringAfterLast('\\')
                    ?.filter { it.code in ASCII_VISIBLE_RANGE && it != '/' && it != '\\' }
                    ?.take(MAX_FILE_NAME_LENGTH)
                    ?.trim()
                    .orEmpty()
            if (baseName.isNotEmpty() && baseName != "." && baseName != "..") return baseName
            val extension =
                fallbackExtension
                    .removePrefix(".")
                    .filter(Char::isLetterOrDigit)
                    .take(MAX_EXTENSION_LENGTH)
                    .ifEmpty { DEFAULT_EXTENSION }
            val prefix = "attachment_$timestampMillis"
            return "$prefix.$extension".take(MAX_FILE_NAME_LENGTH)
        }

        private companion object {
            const val MAX_FILE_NAME_LENGTH = 64
            const val MAX_EXTENSION_LENGTH = 8
            const val DEFAULT_EXTENSION = "bin"
            val ASCII_VISIBLE_RANGE = 0x20..0x7e
        }
    }
