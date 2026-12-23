package com.lnight.valence.features.chatlist.impl.ui

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ChatListRouteTest {
    @Test
    fun requestCompletionSnackbarDoesNotBlockSubsequentNavigationEvents() =
        runTest {
            val snackbarHostState = SnackbarHostState()

            launchMessageRequestSnackbar(this, snackbarHostState, "Request accepted")
            runCurrent()

            assertNotNull(snackbarHostState.currentSnackbarData)
            snackbarHostState.currentSnackbarData?.dismiss()
            runCurrent()
        }
}
