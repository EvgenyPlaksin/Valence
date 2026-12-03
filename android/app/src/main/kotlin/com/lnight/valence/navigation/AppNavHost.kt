@file:OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)

package com.lnight.valence.navigation

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.features.auth.api.AuthState
import com.lnight.valence.features.auth.impl.presentation.OnboardingViewModel
import com.lnight.valence.features.auth.impl.ui.OnboardingRoute
import com.lnight.valence.features.chatlist.api.AddContactDestination
import com.lnight.valence.features.chatlist.api.AddContactNavigator
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.api.ChatListDestination
import com.lnight.valence.features.chatlist.api.ChatListNavigator
import com.lnight.valence.features.chatlist.impl.presentation.AddContactViewModel
import com.lnight.valence.features.chatlist.impl.presentation.ChatListViewModel
import com.lnight.valence.features.chatlist.impl.ui.AddContactRoute
import com.lnight.valence.features.chatlist.impl.ui.ChatListRoute
import com.lnight.valence.features.conversation.api.ConversationDestination
import com.lnight.valence.features.conversation.api.ConversationNavigator
import com.lnight.valence.features.conversation.impl.presentation.ConversationViewModel
import com.lnight.valence.features.conversation.impl.ui.ConversationRoute
import com.lnight.valence.features.settings.impl.presentation.SettingsViewModel
import com.lnight.valence.features.settings.impl.ui.SettingsRoute

@Composable
fun AppNavHost(
    authState: AuthState,
    activity: ComponentActivity,
    versionName: String,
    versionCode: Int,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val initialRoute = if (authState is AuthState.SignedIn) AppRoutes.CHAT_LIST else AppRoutes.ONBOARDING
    val chatListNavigator = remember(navController) { chatListNavigator(navController) }
    val conversationNavigator = remember(navController) { conversationNavigator(navController) }
    val addContactNavigator = remember(navController) { addContactNavigator(navController) }
    ObserveAuthNavigation(authState, navController)
    NavHost(
        navController = navController,
        startDestination = initialRoute,
        modifier = modifier.fillMaxSize(),
        enterTransition = { valenceEnterTransition() },
        exitTransition = { valenceExitTransition() },
        popEnterTransition = { valencePopEnterTransition() },
        popExitTransition = { valencePopExitTransition() },
    ) {
        addOnboardingDestination(activity, navController)
        addChatListDestination(activity, chatListNavigator, conversationNavigator)
        addConversationDestination(activity, addContactNavigator, navController)
        addContactDestination(activity, addContactNavigator, conversationNavigator)
        addSettingsDestination(activity, authState, versionName, versionCode, navController)
    }
}

@Composable
private fun ObserveAuthNavigation(
    authState: AuthState,
    navController: NavHostController,
) {
    LaunchedEffect(authState, navController) {
        when (authState) {
            is AuthState.SignedIn -> {
                if (navController.currentDestination?.route == AppRoutes.ONBOARDING) {
                    navController.navigateToRoot(AppRoutes.CHAT_LIST)
                }
            }

            AuthState.SignedOut,
            AuthState.RegistrationPending,
            -> {
                if (navController.currentDestination?.route != AppRoutes.ONBOARDING) {
                    navController.navigateToRoot(AppRoutes.ONBOARDING)
                }
            }

            AuthState.Loading -> {
                Unit
            }
        }
    }
}

private fun chatListNavigator(navController: NavHostController): ChatListNavigator =
    object : ChatListNavigator {
        override fun navigateTo(destination: ChatListDestination) {
            when (destination) {
                ChatListDestination.ChatList -> {
                    navController.navigate(AppRoutes.CHAT_LIST)
                }

                ChatListDestination.Settings -> {
                    navController.navigate(AppRoutes.SETTINGS)
                }

                is ChatListDestination.AddContact -> {
                    navController.navigate(AppRoutes.addContact(destination.initialTab))
                }
            }
        }
    }

private fun conversationNavigator(navController: NavHostController): ConversationNavigator =
    object : ConversationNavigator {
        override fun navigateTo(destination: ConversationDestination) {
            navController.navigate(AppRoutes.conversation(destination.contactId))
        }
    }

private fun addContactNavigator(navController: NavHostController): AddContactNavigator =
    object : AddContactNavigator {
        override fun navigateTo(destination: AddContactDestination) {
            navController.navigate(AppRoutes.addContact(destination.initialTab))
        }

        override fun navigateBack() {
            navController.popBackStack()
        }
    }

private fun NavGraphBuilder.addOnboardingDestination(
    activity: ComponentActivity,
    navController: NavHostController,
) {
    composable(AppRoutes.ONBOARDING) { entry ->
        OnboardingRoute(
            viewModel = entry.featureViewModel(activity),
            onNavigateToChatList = { navController.navigateToRoot(AppRoutes.CHAT_LIST) },
        )
    }
}

private fun NavGraphBuilder.addChatListDestination(
    activity: ComponentActivity,
    chatListNavigator: ChatListNavigator,
    conversationNavigator: ConversationNavigator,
) {
    composable(AppRoutes.CHAT_LIST) { entry ->
        ChatListRoute(
            viewModel = entry.featureViewModel(activity),
            chatListNavigator = chatListNavigator,
            conversationNavigator = conversationNavigator,
        )
    }
}

private fun NavGraphBuilder.addConversationDestination(
    activity: ComponentActivity,
    addContactNavigator: AddContactNavigator,
    navController: NavHostController,
) {
    composable(
        route = AppRoutes.CONVERSATION_PATTERN,
        arguments = listOf(navArgument(AppRoutes.CONTACT_ID_ARG) { type = NavType.StringType }),
    ) { entry ->
        val contactId =
            entry.arguments
                ?.getString(AppRoutes.CONTACT_ID_ARG)
                ?.let(Uri::decode)
                ?.let(::ContactId)
                ?: error("Conversation contact id is missing")
        ConversationRoute(
            contactId = contactId,
            viewModel = entry.featureViewModel(activity),
            addContactNavigator = addContactNavigator,
            onBack = { navController.popBackStack() },
        )
    }
}

private fun NavGraphBuilder.addContactDestination(
    activity: ComponentActivity,
    addContactNavigator: AddContactNavigator,
    conversationNavigator: ConversationNavigator,
) {
    composable(
        route = AppRoutes.ADD_CONTACT_PATTERN,
        arguments = listOf(navArgument(AppRoutes.INITIAL_TAB_ARG) { type = NavType.StringType }),
    ) { entry ->
        val initialTab =
            entry.arguments
                ?.getString(AppRoutes.INITIAL_TAB_ARG)
                ?.let { value -> AddContactTab.entries.firstOrNull { it.name == value } }
                ?: error("Add Contact tab is missing")
        AddContactRoute(
            viewModel = entry.featureViewModel(activity),
            destination = AddContactDestination(initialTab),
            addContactNavigator = addContactNavigator,
            conversationNavigator = conversationNavigator,
        )
    }
}

private fun NavGraphBuilder.addSettingsDestination(
    activity: ComponentActivity,
    authState: AuthState,
    versionName: String,
    versionCode: Int,
    navController: NavHostController,
) {
    composable(AppRoutes.SETTINGS) { entry ->
        val mailboxId = (authState as? AuthState.SignedIn)?.mailboxId ?: return@composable
        SettingsRoute(
            mailboxId = mailboxId,
            versionName = versionName,
            versionCode = versionCode,
            viewModel = entry.featureViewModel(activity),
            onBack = { navController.popBackStack() },
        )
    }
}

@Composable
private inline fun <reified T : ViewModel> NavBackStackEntry.featureViewModel(activity: ComponentActivity): T =
    viewModel(
        viewModelStoreOwner = this,
        factory = activity.defaultViewModelProviderFactory,
        extras = defaultViewModelCreationExtras,
    )

private fun NavHostController.navigateToRoot(route: String) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

internal object AppRoutes {
    const val ONBOARDING = "onboarding"
    const val CHAT_LIST = "chat-list"
    const val SETTINGS = "settings"
    const val CONTACT_ID_ARG = "contactId"
    const val INITIAL_TAB_ARG = "initialTab"
    const val CONVERSATION_PATTERN = "conversation/{$CONTACT_ID_ARG}"
    const val ADD_CONTACT_PATTERN = "add-contact/{$INITIAL_TAB_ARG}"

    fun conversation(contactId: ContactId): String = "conversation/${Uri.encode(contactId.value)}"

    fun addContact(tab: AddContactTab): String = "add-contact/${tab.name}"
}
