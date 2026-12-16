package com.lnight.valence

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.features.settings.api.AppLockCapability
import com.lnight.valence.navigation.AppLockController
import com.lnight.valence.navigation.ValenceRoot
import com.lnight.valence.notifications.LocalNotificationCoordinator
import com.lnight.valence.notifications.consumeNotificationContactId
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private var pendingNotificationContactId by mutableStateOf<String?>(null)

    @Inject
    lateinit var authSessionObserver: AuthSessionObserver

    @Inject
    lateinit var preferencesRepository: PreferencesRepository

    @Inject
    lateinit var appLockCapability: AppLockCapability

    @Inject
    lateinit var appLockController: AppLockController

    @Inject
    lateinit var conversationRepository: ConversationRepository

    @Inject
    lateinit var localNotificationCoordinator: LocalNotificationCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) pendingNotificationContactId = consumeNotificationContactId(intent)
        setContent {
            ValenceRoot(
                authSessionObserver = authSessionObserver,
                preferencesRepository = preferencesRepository,
                appLockCapability = appLockCapability,
                appLockController = appLockController,
                activity = this,
                conversationRepository = conversationRepository,
                notificationCoordinator = localNotificationCoordinator,
                pendingNotificationContactId = pendingNotificationContactId,
                onNotificationDestinationConsumed = { pendingNotificationContactId = null },
            )
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingNotificationContactId = consumeNotificationContactId(intent)
    }

    override fun onStart() {
        super.onStart()
        localNotificationCoordinator.setForeground(true)
    }

    override fun onStop() {
        localNotificationCoordinator.setForeground(false)
        super.onStop()
    }
}
