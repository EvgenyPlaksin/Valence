@file:OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)

package com.lnight.valence.navigation

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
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
import com.lnight.valence.features.conversation.api.ConversationTransitionOrigin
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
    val slideOffsetPx = with(LocalDensity.current) { SCREEN_TRANSITION_OFFSET.roundToPx() }
    var pendingConversation by remember { mutableStateOf<ConversationDestination?>(null) }
    val chatListNavigator = remember(navController) { chatListNavigator(navController) }
    val conversationNavigator =
        remember(navController) {
            conversationNavigator(navController) { pendingConversation = it }
        }
    val addContactNavigator = remember(navController) { addContactNavigator(navController) }
    ObserveAuthNavigation(authState, navController)
    LaunchedEffect(pendingConversation, navController) {
        val destination = pendingConversation ?: return@LaunchedEffect
        if (destination.transitionOrigin != null) {
            if (pendingConversation == destination) {
                navController.navigate(AppRoutes.conversation(destination.contactId)) {
                    launchSingleTop = true
                }
            }
        }
    }
    Box(modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = initialRoute,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { valenceEnterTransition(pendingConversation != null, slideOffsetPx) },
            exitTransition = { valenceExitTransition(pendingConversation != null, slideOffsetPx) },
            popEnterTransition = { valencePopEnterTransition(slideOffsetPx) },
            popExitTransition = { valencePopExitTransition(slideOffsetPx) },
        ) {
            addOnboardingDestination(activity, navController)
            addChatListDestination(activity, chatListNavigator, conversationNavigator)
            addConversationDestination(activity, addContactNavigator, navController)
            addContactDestination(activity, addContactNavigator, conversationNavigator)
            addSettingsDestination(activity, authState, versionName, versionCode, navController)
        }
        ConversationMorphOverlay(
            origin = pendingConversation?.transitionOrigin,
            onFinished = { origin ->
                if (pendingConversation?.transitionOrigin == origin) pendingConversation = null
            },
        )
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
                return@LaunchedEffect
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

private fun conversationNavigator(
    navController: NavHostController,
    onMorphRequested: (ConversationDestination) -> Unit,
): ConversationNavigator =
    object : ConversationNavigator {
        override fun navigateTo(destination: ConversationDestination) {
            if (destination.transitionOrigin == null) {
                navController.navigateToConversation(destination)
            } else {
                onMorphRequested(destination)
            }
        }
    }

internal fun NavHostController.navigateToConversation(destination: ConversationDestination) {
    val cameFromContactImport = currentDestination?.route == AppRoutes.ADD_CONTACT_PATTERN
    navigate(AppRoutes.conversation(destination.contactId)) {
        if (cameFromContactImport) {
            popUpTo(AppRoutes.CHAT_LIST)
        }
        launchSingleTop = true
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
    const val CONVERSATION_ROUTE_PREFIX = "conversation/"
    const val CONTACT_ID_ARG = "contactId"
    const val INITIAL_TAB_ARG = "initialTab"
    const val CONVERSATION_PATTERN = "conversation/{$CONTACT_ID_ARG}"
    const val ADD_CONTACT_PATTERN = "add-contact/{$INITIAL_TAB_ARG}"

    fun conversation(contactId: ContactId): String = "conversation/${Uri.encode(contactId.value)}"

    fun addContact(tab: AddContactTab): String = "add-contact/${tab.name}"
}

@Composable
internal fun ConversationMorphOverlay(
    origin: ConversationTransitionOrigin?,
    onFinished: (ConversationTransitionOrigin) -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    val finishCallback by rememberUpdatedState(onFinished)
    LaunchedEffect(origin) {
        if (origin != null) {
            progress.snapTo(0f)
            alpha.snapTo(1f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(CONVERSATION_MORPH_DURATION, easing = CONVERSATION_MORPH_EASING),
            )
            alpha.animateTo(targetValue = 0f, animationSpec = tween(CONVERSATION_MORPH_FADE_DURATION))
            finishCallback(origin)
        }
    }
    if (origin != null) {
        val morphColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer
        Canvas(
            modifier = Modifier.fillMaxSize(),
        ) {
            drawConversationMorph(
                origin = origin,
                progress = progress.value,
                alpha = alpha.value,
                color = morphColor,
            )
        }
    }
}

private fun DrawScope.drawConversationMorph(
    origin: ConversationTransitionOrigin,
    progress: Float,
    alpha: Float,
    color: Color,
) {
    val left = lerp(origin.left, 0f, progress)
    val top = lerp(origin.top, 0f, progress)
    val right = lerp(origin.right, size.width, progress)
    val bottom = lerp(origin.bottom, size.height, progress)
    val radius = lerp(origin.cornerRadius, 44.dp.toPx(), progress)
    drawRoundRect(
        color = color,
        topLeft = Offset(left, top),
        size = Size(right - left, bottom - top),
        cornerRadius = CornerRadius(radius),
        alpha = alpha,
    )
}

private val SCREEN_TRANSITION_OFFSET = 40.dp
private const val CONVERSATION_MORPH_DURATION = 270
private const val CONVERSATION_MORPH_FADE_DURATION = 60
private val CONVERSATION_MORPH_EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
