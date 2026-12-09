package com.lnight.valence.features.contacts.api

import com.lnight.valence.core.model.ContactId

interface ContactsNavigator {
    fun openConversation(contactId: ContactId)

    fun openAddContact()

    fun openSettings()
}
