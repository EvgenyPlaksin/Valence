@file:OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)

package com.lnight.valence.navigation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lnight.valence.R
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.uitheme.ValenceCookieShape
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
import com.lnight.valence.features.contacts.api.ContactsNavigator
import com.lnight.valence.features.contacts.impl.presentation.ContactsViewModel
import com.lnight.valence.features.contacts.impl.ui.ContactsRoute
import com.lnight.valence.features.conversation.api.ConversationDestination
import com.lnight.valence.features.conversation.api.ConversationNavigator
import com.lnight.valence.features.conversation.api.ConversationTransitionOrigin
import com.lnight.valence.features.conversation.impl.presentation.ConversationViewModel
import com.lnight.valence.features.conversation.impl.ui.ConversationRoute
import com.lnight.valence.features.settings.impl.presentation.SettingsViewModel
import com.lnight.valence.features.settings.impl.ui.SettingsRoute
import com.lnight.valence.notifications.LocalNotificationCoordinator

internal fun chatsTabUnreadCount(summaries: List<ConversationSummary>): Int =
    summaries.filterNot { it.isMuted }.sumOf { it.unreadCount }.coerceAtLeast(0)

internal fun shouldShowHomeBottomNavigation(
    route: String?,
    messageRequestsVisible: Boolean,
): Boolean =
    when (route) {
        AppRoutes.CHAT_LIST -> !messageRequestsVisible
        AppRoutes.CONTACTS -> true
        else -> false
    }

@Composable
@Suppress("LongMethod")
fun AppNavHost(
    authState: AuthState,
    activity: ComponentActivity,
    versionName: String,
    versionCode: Int,
    conversationRepository: ConversationRepository,
    notificationCoordinator: LocalNotificationCoordinator? = null,
    pendingNotificationContactId: String? = null,
    onNotificationDestinationConsumed: () -> Unit = {},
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
    val contactsNavigator = remember(navController) { contactsNavigator(navController) }
    val currentRoute by navController.currentBackStackEntryAsState()
    val route = currentRoute?.destination?.route
    val activeContactId =
        if (route == AppRoutes.CONVERSATION_PATTERN) {
            currentRoute
                ?.arguments
                ?.getString(AppRoutes.CONTACT_ID_ARG)
                ?.let(Uri::decode)
                ?.let(::ContactId)
        } else {
            null
        }
    val showHomeShell =
        route == AppRoutes.CHAT_LIST ||
            route == AppRoutes.CONTACTS
    val summaries by conversationRepository.observeSummaries().collectAsState(initial = emptyList())
    val unreadCount = chatsTabUnreadCount(summaries)
    var addContactExpanded by remember { mutableStateOf(false) }
    var messageRequestsVisible by remember { mutableStateOf(false) }
    val chatListScrollToTopRequest = remember { mutableIntStateOf(0) }
    val contactsScrollToTopRequest = remember { mutableIntStateOf(0) }
    ObserveAuthNavigation(authState, navController)
    LaunchedEffect(activeContactId) {
        notificationCoordinator?.setActiveContact(activeContactId)
    }
    LaunchedEffect(showHomeShell) {
        notificationCoordinator?.setHomeSurfaceVisible(showHomeShell)
    }
    NotificationDestinationEffect(
        navController = navController,
        authState = authState,
        pendingContactId = pendingNotificationContactId,
        onConsumed = onNotificationDestinationConsumed,
    )
    NotificationPermissionPromptEffect(activity, authState, route)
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
            addChatListDestination(
                activity,
                chatListNavigator,
                conversationNavigator,
                chatListScrollToTopRequest,
                onMessageRequestsVisibilityChanged = { visible ->
                    messageRequestsVisible = visible
                    addContactExpanded = false
                },
            )
            addContactsDestination(activity, contactsNavigator, contactsScrollToTopRequest)
            addConversationDestination(activity, addContactNavigator, navController)
            addContactDestination(activity, addContactNavigator, conversationNavigator)
            addSettingsDestination(activity, authState, versionName, versionCode, navController)
        }
        if (shouldShowHomeBottomNavigation(route, messageRequestsVisible)) {
            HomeBottomNavigation(
                selectedChats = route == AppRoutes.CHAT_LIST,
                unreadCount = unreadCount,
                expanded = addContactExpanded,
                onChats = {
                    addContactExpanded = false
                    if (route == AppRoutes.CHAT_LIST) chatListScrollToTopRequest.intValue += 1
                    navController.navigate(AppRoutes.CHAT_LIST) {
                        popUpTo(AppRoutes.CHAT_LIST) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onContacts = {
                    addContactExpanded = false
                    if (route == AppRoutes.CONTACTS) contactsScrollToTopRequest.intValue += 1
                    navController.navigate(AppRoutes.CONTACTS) {
                        popUpTo(AppRoutes.CHAT_LIST) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onToggleFab = { addContactExpanded = !addContactExpanded },
                onScan = {
                    addContactExpanded = false
                    navController.navigate(AppRoutes.addContact(AddContactTab.Scan)) {
                        launchSingleTop = true
                    }
                },
                onPaste = {
                    addContactExpanded = false
                    navController.navigate(AppRoutes.addContact(AddContactTab.Paste)) {
                        launchSingleTop = true
                    }
                },
            )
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

@Composable
private fun NotificationDestinationEffect(
    navController: NavHostController,
    authState: AuthState,
    pendingContactId: String?,
    onConsumed: () -> Unit,
) {
    LaunchedEffect(pendingContactId, authState, navController) {
        val contactValue = pendingContactId ?: return@LaunchedEffect
        if (authState !is AuthState.SignedIn) return@LaunchedEffect
        navController.navigateToConversation(ConversationDestination(ContactId(contactValue)))
        onConsumed()
    }
}

@Composable
private fun NotificationPermissionPromptEffect(
    activity: ComponentActivity,
    authState: AuthState,
    route: String?,
) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(authState, route) {
        if (authState !is AuthState.SignedIn || route != AppRoutes.CHAT_LIST) return@LaunchedEffect
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        val promptPreferences =
            activity.getSharedPreferences(AppRoutes.NOTIFICATION_PROMPT_PREFERENCES, Context.MODE_PRIVATE)
        if (promptPreferences.getBoolean(AppRoutes.NOTIFICATION_PROMPTED_KEY, false)) return@LaunchedEffect
        promptPreferences.edit().putBoolean(AppRoutes.NOTIFICATION_PROMPTED_KEY, true).apply()
        if (
            !NotificationManagerCompat.from(activity).areNotificationsEnabled() &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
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
    scrollToTopRequest: androidx.compose.runtime.MutableIntState,
    onMessageRequestsVisibilityChanged: (Boolean) -> Unit,
) {
    composable(AppRoutes.CHAT_LIST) { entry ->
        ChatListRoute(
            viewModel = entry.featureViewModel(activity),
            chatListNavigator = chatListNavigator,
            conversationNavigator = conversationNavigator,
            scrollToTopRequest = scrollToTopRequest.intValue,
            onMessageRequestsVisibilityChanged = onMessageRequestsVisibilityChanged,
        )
    }
}

private fun contactsNavigator(navController: NavHostController): ContactsNavigator =
    object : ContactsNavigator {
        override fun openConversation(contactId: ContactId) {
            navController.navigateToConversation(ConversationDestination(contactId))
        }

        override fun openAddContact() {
            navController.navigate(AppRoutes.addContact(AddContactTab.Paste))
        }

        override fun openSettings() {
            navController.navigate(AppRoutes.SETTINGS)
        }
    }

private fun NavGraphBuilder.addContactsDestination(
    activity: ComponentActivity,
    navigator: ContactsNavigator,
    scrollToTopRequest: androidx.compose.runtime.MutableIntState,
) {
    composable(AppRoutes.CONTACTS) { entry ->
        ContactsRoute(
            viewModel = entry.featureViewModel(activity),
            navigator = navigator,
            onAddContact = { navigator.openAddContact() },
            scrollToTopRequest = scrollToTopRequest.intValue,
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

@Composable
@Suppress("LongMethod")
internal fun HomeBottomNavigation(
    selectedChats: Boolean,
    unreadCount: Int,
    expanded: Boolean,
    fabVisible: Boolean = true,
    onChats: () -> Unit,
    onContacts: () -> Unit,
    onToggleFab: () -> Unit,
    onScan: () -> Unit,
    onPaste: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val navigationItemVerticalOffset =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) 8.dp else 0.dp
    val scrimAlpha by
        animateFloatAsState(
            targetValue = if (expanded) 0.45f else 0f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
            label = "home-fab-scrim",
        )
    val fabRotation by
        animateFloatAsState(
            targetValue = if (expanded) 90f else 0f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 260f),
            label = "home-fab-rotation",
        )
    val fabScale by
        animateFloatAsState(
            targetValue = if (expanded) 0.9f else 1f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 260f),
            label = "home-fab-scale",
        )
    val iconRotation by
        animateFloatAsState(
            targetValue = if (expanded) 45f else 0f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 260f),
            label = "home-fab-icon-rotation",
        )
    val fabColor by
        animateColorAsState(
            targetValue = if (expanded) colors.primaryContainer else colors.primary,
            animationSpec = tween(260),
            label = "home-fab-color",
        )
    val iconColor by
        animateColorAsState(
            targetValue = if (expanded) colors.onPrimaryContainer else colors.onPrimary,
            animationSpec = tween(260),
            label = "home-fab-icon-color",
        )
    var scanVisible by remember { mutableStateOf(false) }
    var pasteVisible by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded) {
            scanVisible = true
            kotlinx.coroutines.delay(SPEED_DIAL_PASTE_DELAY_MILLIS)
            pasteVisible = true
        } else {
            pasteVisible = false
            kotlinx.coroutines.delay(SPEED_DIAL_SCAN_DELAY_MILLIS)
            scanVisible = false
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        NavigationBar(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .height(HOME_BOTTOM_NAVIGATION_HEIGHT)
                    .testTag("home-bottom-navigation"),
        ) {
            NavigationBarItem(
                modifier = Modifier.offset(y = navigationItemVerticalOffset).testTag("home-nav-chats-item"),
                selected = selectedChats,
                onClick = onChats,
                icon = {
                    BadgedBox(
                        badge = {
                            if (unreadCount > 0) {
                                Badge {
                                    Text(
                                        if (unreadCount > MAX_UNREAD_BADGE_COUNT) {
                                            stringResource(R.string.app_nav_unread_overflow)
                                        } else {
                                            unreadCount.toString()
                                        },
                                    )
                                }
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(com.lnight.valence.core.uitheme.R.drawable.ic_symbol_chat),
                            contentDescription = stringResource(R.string.app_nav_chats),
                        )
                    }
                },
                label = { Text(stringResource(R.string.app_nav_chats)) },
            )
            NavigationBarItem(
                modifier = Modifier.offset(y = navigationItemVerticalOffset).testTag("home-nav-contacts-item"),
                selected = !selectedChats,
                onClick = onContacts,
                icon = {
                    Icon(
                        painter = painterResource(com.lnight.valence.core.uitheme.R.drawable.ic_symbol_person_add),
                        contentDescription = stringResource(R.string.app_nav_contacts),
                    )
                },
                label = { Text(stringResource(R.string.app_nav_contacts)) },
            )
        }
        if (fabVisible) {
            if (scrimAlpha > 0f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = scrimAlpha))
                        .clickable(onClick = onToggleFab),
                )
                Column(
                    Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 190.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HomeFabSpeedDial(
                        visible = scanVisible,
                        label = stringResource(R.string.app_nav_scan_qr),
                        icon = com.lnight.valence.core.uitheme.R.drawable.ic_symbol_qr_code_scanner,
                        onClick = onScan,
                    )
                    HomeFabSpeedDial(
                        visible = pasteVisible,
                        label = stringResource(R.string.app_nav_paste_link),
                        icon = com.lnight.valence.core.uitheme.R.drawable.ic_symbol_link,
                        onClick = onPaste,
                    )
                }
            }
            Surface(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 96.dp)
                    .size(84.dp)
                    .graphicsLayer {
                        rotationZ = fabRotation
                        scaleX = fabScale
                        scaleY = fabScale
                    }.clip(ValenceCookieShape)
                    .clickable(onClick = onToggleFab)
                    .testTag("home-add-contact-fab"),
                shape = ValenceCookieShape,
                color = fabColor,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(com.lnight.valence.core.uitheme.R.drawable.ic_symbol_add),
                        contentDescription =
                            stringResource(
                                if (expanded) R.string.app_nav_speed_dial_close else R.string.app_nav_speed_dial_open,
                            ),
                        modifier = Modifier.size(34.dp).rotate(iconRotation),
                        tint = iconColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeFabSpeedDial(
    visible: Boolean,
    label: String,
    icon: Int,
    onClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter =
            fadeIn(animationSpec = spring(dampingRatio = 0.64f)) +
                slideInVertically(animationSpec = spring(dampingRatio = 0.64f), initialOffsetY = { it / 2 }) +
                scaleIn(animationSpec = spring(dampingRatio = 0.64f)),
        exit =
            fadeOut(animationSpec = spring(stiffness = 420f)) +
                slideOutVertically(animationSpec = spring(stiffness = 420f), targetOffsetY = { it / 2 }) +
                scaleOut(animationSpec = spring(dampingRatio = 0.82f)),
    ) {
        Surface(
            modifier = Modifier.height(48.dp).clip(CircleShape).clickable(onClick = onClick),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(label)
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

internal object AppRoutes {
    const val ONBOARDING = "onboarding"
    const val CHAT_LIST = "chat-list"
    const val CONTACTS = "contacts"
    const val SETTINGS = "settings"
    const val CONVERSATION_ROUTE_PREFIX = "conversation/"
    const val CONTACT_ID_ARG = "contactId"
    const val INITIAL_TAB_ARG = "initialTab"
    const val CONVERSATION_PATTERN = "conversation/{$CONTACT_ID_ARG}"
    const val ADD_CONTACT_PATTERN = "add-contact/{$INITIAL_TAB_ARG}"
    const val NOTIFICATION_PROMPT_PREFERENCES = "notification-permission"
    const val NOTIFICATION_PROMPTED_KEY = "prompted"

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
private val HOME_BOTTOM_NAVIGATION_HEIGHT = 80.dp
private const val MAX_UNREAD_BADGE_COUNT = 99
private const val CONVERSATION_MORPH_DURATION = 270
private const val CONVERSATION_MORPH_FADE_DURATION = 60
private const val SPEED_DIAL_SCAN_DELAY_MILLIS = 45L
private const val SPEED_DIAL_PASTE_DELAY_MILLIS = 55L
private val CONVERSATION_MORPH_EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
