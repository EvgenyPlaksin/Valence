package com.lnight.valence

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.navigation.ValenceRoot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var authSessionObserver: AuthSessionObserver

    @Inject
    lateinit var preferencesRepository: PreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ValenceRoot(
                authSessionObserver = authSessionObserver,
                preferencesRepository = preferencesRepository,
                activity = this,
            )
        }
    }
}
