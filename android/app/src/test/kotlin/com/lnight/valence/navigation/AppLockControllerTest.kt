package com.lnight.valence.navigation

import android.app.Application
import android.view.WindowManager
import androidx.fragment.app.FragmentActivity
import com.lnight.valence.core.model.AppPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AppLockControllerTest {
    @Test
    fun `enabled preference locks after initialization`() {
        val controller = controller()

        assertFalse(controller.state.value.isInitialized)
        controller.onPreferencesChanged(AppPreferences(appLockEnabled = true))

        assertTrue(controller.state.value.isInitialized)
        assertTrue(controller.state.value.isLocked)
    }

    @Test
    fun `disabled preference initializes unlocked`() {
        val controller = controller()

        controller.onPreferencesChanged(AppPreferences())

        assertFalse(controller.state.value.isLocked)
    }

    @Test
    fun `zero timeout locks on every background return`() {
        val clock = FakeElapsedRealtimeClock()
        val controller = controller(clock)
        controller.onPreferencesChanged(AppPreferences(appLockEnabled = true))
        controller.onAuthenticationStarted()
        controller.onAuthenticationSucceeded()
        controller.onProcessStopped()
        clock.advance(1L)

        controller.onProcessStarted(authenticationAvailable = true)

        assertTrue(controller.state.value.isLocked)
    }

    @Test
    fun `one minute timeout stays unlocked just before the boundary`() {
        val state = unlockedController(timeoutMinutes = 1)
        state.controller.onProcessStopped()
        state.clock.advance(59_999L)

        state.controller.onProcessStarted(authenticationAvailable = true)

        assertFalse(state.controller.state.value.isLocked)
    }

    @Test
    fun `one minute timeout locks at the boundary`() {
        val state = unlockedController(timeoutMinutes = 1)
        state.controller.onProcessStopped()
        state.clock.advance(60_000L)

        state.controller.onProcessStarted(authenticationAvailable = true)

        assertTrue(state.controller.state.value.isLocked)
    }

    @Test
    fun `five minute timeout stays unlocked before the boundary and locks at it`() {
        val state = unlockedController(timeoutMinutes = 5)
        state.controller.onProcessStopped()
        state.clock.advance(299_999L)
        state.controller.onProcessStarted(authenticationAvailable = true)

        assertFalse(state.controller.state.value.isLocked)

        state.controller.onProcessStopped()
        state.clock.advance(300_000L)
        state.controller.onProcessStarted(authenticationAvailable = true)

        assertTrue(state.controller.state.value.isLocked)
    }

    @Test
    fun `prompt stop and start does not re-lock before authentication completes`() {
        val clock = FakeElapsedRealtimeClock()
        val controller = controller(clock)
        controller.onPreferencesChanged(AppPreferences(appLockEnabled = true, appLockTimeoutMinutes = 0))
        controller.onAuthenticationStarted()
        controller.onProcessStopped()
        clock.advance(5_000L)

        controller.onProcessStarted(authenticationAvailable = true)

        assertTrue(controller.state.value.isLocked)
        assertEquals(null, controller.state.value.error)
        controller.onAuthenticationSucceeded()
        assertFalse(controller.state.value.isLocked)
    }

    @Test
    fun `authentication cancellation and failure keep the app locked`() {
        val controller = controller()
        controller.onPreferencesChanged(AppPreferences(appLockEnabled = true))
        controller.onAuthenticationStarted()
        controller.onAuthenticationFailed(AppLockError.AuthenticationCancelled)

        assertTrue(controller.state.value.isLocked)
        assertEquals(AppLockError.AuthenticationCancelled, controller.state.value.error)

        controller.onAuthenticationStarted()
        controller.onAuthenticationFailed(AppLockError.AuthenticationFailed)

        assertTrue(controller.state.value.isLocked)
        assertEquals(AppLockError.AuthenticationFailed, controller.state.value.error)
    }

    @Test
    fun `disabling app lock immediately unlocks and clears errors`() {
        val controller = controller()
        controller.onPreferencesChanged(AppPreferences(appLockEnabled = true))
        controller.onAuthenticationFailed(AppLockError.AuthenticationFailed)

        controller.onPreferencesChanged(AppPreferences(appLockEnabled = false))

        assertFalse(controller.state.value.isLocked)
        assertEquals(null, controller.state.value.error)
    }

    @Test
    fun `enabling app lock during the current session does not lock immediately`() {
        val controller = controller()
        controller.onPreferencesChanged(AppPreferences())

        controller.onPreferencesChanged(AppPreferences(appLockEnabled = true))

        assertFalse(controller.state.value.isLocked)
    }

    @Test
    fun `missing device authentication fails closed`() {
        val state = unlockedController(timeoutMinutes = 5)
        state.controller.onProcessStopped()

        state.controller.onProcessStarted(authenticationAvailable = false)

        assertTrue(state.controller.state.value.isLocked)
        assertEquals(AppLockError.AuthenticationUnavailable, state.controller.state.value.error)
    }

    @Test
    fun `api 26 through 29 uses credential compatible mode`() {
        assertEquals(
            AppLockAuthenticatorPolicy.DeviceCredentialCompatible,
            appLockAuthenticatorPolicy(26),
        )
        assertEquals(
            AppLockAuthenticatorPolicy.DeviceCredentialCompatible,
            appLockAuthenticatorPolicy(29),
        )
    }

    @Test
    fun `api 30 and newer use combined strong biometric and device credential mode`() {
        assertEquals(
            AppLockAuthenticatorPolicy.StrongBiometricWithDeviceCredential,
            appLockAuthenticatorPolicy(30),
        )
        assertEquals(
            AppLockAuthenticatorPolicy.StrongBiometricWithDeviceCredential,
            appLockAuthenticatorPolicy(35),
        )
    }

    @Test
    fun `window secure flag tracks app lock preference`() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).get()

        applyAppLockWindowSecurity(activity.window, enabled = true)

        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)

        applyAppLockWindowSecurity(activity.window, enabled = false)

        assertFalse(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
    }

    private fun controller(clock: FakeElapsedRealtimeClock = FakeElapsedRealtimeClock()) = AppLockController(clock)

    private fun unlockedController(timeoutMinutes: Int): ControllerAndClock {
        val clock = FakeElapsedRealtimeClock()
        val controller = AppLockController(clock)
        controller.onPreferencesChanged(AppPreferences(appLockEnabled = true, appLockTimeoutMinutes = timeoutMinutes))
        controller.onAuthenticationStarted()
        controller.onAuthenticationSucceeded()
        return ControllerAndClock(controller, clock)
    }

    private data class ControllerAndClock(
        val controller: AppLockController,
        val clock: FakeElapsedRealtimeClock,
    )

    private class FakeElapsedRealtimeClock : ElapsedRealtimeClock {
        private var currentMillis = 0L

        override fun nowMillis(): Long = currentMillis

        fun advance(millis: Long) {
            currentMillis += millis
        }
    }
}
