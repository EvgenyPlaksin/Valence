package com.lnight.valence

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.repository.InboundConnectionController
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.features.auth.api.AuthState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class BackgroundDeliveryCoordinator
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val authSessionObserver: AuthSessionObserver,
        private val preferencesRepository: PreferencesRepository,
        private val inboundConnectionController: InboundConnectionController,
        private val syncScheduler: WorkManagerBackgroundSyncScheduler,
        dispatchers: DispatcherProvider,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
        private val processForeground = MutableStateFlow(false)
        private val lifecycleObserver =
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    processForeground.value = true
                    inboundConnectionController.setForegroundLease(true)
                }

                override fun onStop(owner: LifecycleOwner) {
                    processForeground.value = false
                    inboundConnectionController.setForegroundLease(false)
                }
            }
        private val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        private var networkAvailable = false
        private var serviceRequested = false
        private var started = false

        private val networkCallback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    updateNetworkAvailability(true)
                }

                override fun onLost(network: Network) {
                    updateNetworkAvailability(hasInternetNetwork())
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    updateNetworkAvailability(
                        networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                    )
                }
            }

        fun start() {
            if (started) return
            started = true
            syncScheduler.schedulePeriodic()
            updateNetworkAvailability(hasInternetNetwork())
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
            ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)
            scope.launch {
                combine(
                    authSessionObserver.state,
                    preferencesRepository.observe(),
                    processForeground,
                ) { auth, preferences, foreground ->
                    DeliveryPreference(
                        authResolved = auth !is AuthState.Loading,
                        signedIn = auth is AuthState.SignedIn,
                        instantEnabled = preferences.instantBackgroundDelivery,
                        foreground = foreground,
                    )
                }.catch { failure ->
                    Log.e(TAG, "Unable to observe background delivery settings (${failure.javaClass.simpleName})")
                }.collect(::applyPreference)
            }
        }

        private fun applyPreference(preference: DeliveryPreference) {
            if (!preference.authResolved) return
            val shouldRunService = preference.signedIn && preference.instantEnabled
            if (!shouldRunService) {
                stopRemoteService()
            } else if (preference.foreground && !serviceRequested) {
                startRemoteService()
            }
        }

        private fun startRemoteService() {
            val intent = Intent(context, RemoteMessagingService::class.java)
            inboundConnectionController.setPersistentLease(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    ContextCompat.startForegroundService(context, intent)
                    serviceRequested = true
                } catch (_: android.app.ForegroundServiceStartNotAllowedException) {
                    inboundConnectionController.setPersistentLease(false)
                    Log.i(TAG, "Background messaging service start deferred until foreground")
                }
            } else {
                ContextCompat.startForegroundService(context, intent)
                serviceRequested = true
            }
        }

        private fun stopRemoteService() {
            context.stopService(Intent(context, RemoteMessagingService::class.java))
            inboundConnectionController.setPersistentLease(false)
            serviceRequested = false
        }

        private fun updateNetworkAvailability(available: Boolean) {
            val recovered = !networkAvailable && available
            networkAvailable = available
            inboundConnectionController.setNetworkAvailable(available)
            if (recovered) syncScheduler.scheduleNetworkRecoveryPull()
        }

        private fun hasInternetNetwork(): Boolean =
            connectivityManager
                .activeNetwork
                ?.let { connectivityManager.getNetworkCapabilities(it) }
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        private data class DeliveryPreference(
            val authResolved: Boolean,
            val signedIn: Boolean,
            val instantEnabled: Boolean,
            val foreground: Boolean,
        )

        private companion object {
            const val TAG = "BackgroundDelivery"
        }
    }
