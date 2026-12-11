package com.lnight.valence.core.uitheme.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ValenceAvatarStyleTest {
    @Test
    fun sameMailboxIdAlwaysSelectsTheSameShapeAndPastel() {
        val first = valenceAvatarStyle("mbx_contact_123")
        val second = valenceAvatarStyle("mbx_contact_123")

        assertEquals(first, second)
    }

    @Test
    fun missingMailboxIdUsesTheDefaultAvatarStyle() {
        assertEquals(
            ValenceAvatarStyle(ValenceAvatarShape.Cookie, ValencePastel.Lavender),
            valenceAvatarStyle(null),
        )
    }

    @Test
    fun contactEmblemInitialsUseAtMostTheFirstLetterOfTwoNameParts() {
        assertEquals("B", contactEmblemInitials("Bob"))
        assertEquals("BS", contactEmblemInitials("Bob Smith"))
        assertEquals("BS", contactEmblemInitials("  Bob   Smith Jones "))
    }

    @Test
    fun contactMailboxIdAndItsHashSelectTheSameAvatarStyle() {
        val mailboxId = "mbx_test"

        assertEquals(
            valenceAvatarStyle(mailboxId),
            valenceAvatarStyleFromHash(mailboxId.hashCode()),
        )
    }
}
