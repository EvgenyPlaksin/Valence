package com.lnight.valence

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.features.settings.api.AppLockCapability
import com.lnight.valence.navigation.AppLockController
import com.lnight.valence.navigation.ValenceRoot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ValenceRoot(
                authSessionObserver = authSessionObserver,
                preferencesRepository = preferencesRepository,
                appLockCapability = appLockCapability,
                appLockController = appLockController,
                activity = this,
                conversationRepository = conversationRepository,
            )
        }
    }
}
