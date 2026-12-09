package com.lnight.valence.features.contacts.impl.domain

import com.lnight.valence.core.model.ContactDirectoryEntry
import javax.inject.Inject

data class ContactSection(
    val letter: Char,
    val entries: List<ContactDirectoryEntry>,
)

class GroupContactsUseCase
    @Inject
    constructor() {
        operator fun invoke(entries: List<ContactDirectoryEntry>): List<ContactSection> =
            entries
                .groupBy { entry -> sectionLetter(entry.contact.displayName) }
                .map { (letter, contacts) ->
                    ContactSection(
                        letter = letter,
                        entries =
                            contacts.sortedWith(
                                compareBy<ContactDirectoryEntry> {
                                    it.contact.displayName
                                        .trim()
                                        .lowercase()
                                }.thenBy { it.contact.id.value },
                            ),
                    )
                }.sortedBy { sectionOrder(it.letter) }

        private fun sectionLetter(name: String): Char =
            name
                .trim()
                .lowercase()
                .firstOrNull { it.isLetterOrDigit() }
                ?.let(::latinLetterKey)
                ?.takeIf { it in 'A'..'Z' }
                ?: '#'

        private fun latinLetterKey(char: Char): Char =
            when (char) {
                'à', 'á', 'â', 'ã', 'ä', 'å', 'ā', 'ă', 'ą' -> 'A'
                'ç', 'ć', 'ĉ', 'ċ', 'č' -> 'C'
                'ď', 'đ' -> 'D'
                'è', 'é', 'ê', 'ë', 'ē', 'ĕ', 'ė', 'ę', 'ě' -> 'E'
                'ì', 'í', 'î', 'ï', 'ī', 'ĭ', 'į', 'ı' -> 'I'
                'ñ', 'ń', 'ņ', 'ň' -> 'N'
                'ò', 'ó', 'ô', 'õ', 'ö', 'ø', 'ō', 'ŏ', 'ő' -> 'O'
                'ŕ', 'ŗ', 'ř' -> 'R'
                'ś', 'ŝ', 'ş', 'š' -> 'S'
                'ù', 'ú', 'û', 'ü', 'ū', 'ŭ', 'ů', 'ű', 'ų' -> 'U'
                'ý', 'ÿ', 'ŷ', 'ź', 'ż', 'ž' -> 'Z'
                else -> char.uppercaseChar()
            }

        private fun sectionOrder(letter: Char): Int = if (letter == '#') NUMBER_SECTION_ORDER else letter - 'A'

        private companion object {
            const val NUMBER_SECTION_ORDER = 26
        }
    }
