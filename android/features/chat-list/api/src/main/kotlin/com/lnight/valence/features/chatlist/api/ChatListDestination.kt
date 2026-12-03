package com.lnight.valence.features.chatlist.api

sealed interface ChatListDestination {
    data object ChatList : ChatListDestination

    data object Settings : ChatListDestination

    data class AddContact(
        val initialTab: AddContactTab,
    ) : ChatListDestination
}

enum class AddContactTab {
    Scan,
    Paste,
}

data class AddContactDestination(
    val initialTab: AddContactTab = AddContactTab.Scan,
)

interface ChatListNavigator {
    fun navigateTo(destination: ChatListDestination)
}

interface AddContactNavigator {
    fun navigateTo(destination: AddContactDestination)

    fun navigateBack()
}
