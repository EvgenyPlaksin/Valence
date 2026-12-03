package com.lnight.valence.features.auth.impl.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiEvent
import com.lnight.valence.features.auth.impl.presentation.OnboardingViewModel
import kotlinx.coroutines.flow.collect

@Composable
fun OnboardingRoute(
    viewModel: OnboardingViewModel,
    onNavigateToChatList: () -> Unit,
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                OnboardingUiEvent.NavigateToChatList -> onNavigateToChatList()
            }
        }
    }
    OnboardingScreen(
        state = state.value,
        onAction = viewModel::onAction,
    )
}
