package com.lnight.valence.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentFilenameSanitizerTest {
    private val sanitizer = AttachmentFilenameSanitizer()

    @Test
    fun `keeps only the basename and removes non ascii and control characters`() {
        assertEquals(
            "secretname.txt",
            sanitizer.sanitize("../../storage/username/secret\u00e9name.txt\u0000", 1_700_000_000_000L, "jpg"),
        )
    }

    @Test
    fun `uses bounded fallback for missing or traversal-only names`() {
        val fallback = sanitizer.sanitize("../..", 1_700_000_000_000L, ".jpg")

        assertEquals("attachment_1700000000000.jpg", fallback)
        assertTrue(sanitizer.sanitize("x".repeat(90), 0, "jpg").length <= 64)
    }
}
