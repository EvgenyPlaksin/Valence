package com.lnight.valence

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.biometric.BiometricManager
import com.lnight.valence.features.settings.api.AppLockCapability
import com.lnight.valence.navigation.ElapsedRealtimeClock
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AndroidAppLockBindings {
    @Binds
    @Singleton
    abstract fun bindElapsedRealtimeClock(implementation: AndroidElapsedRealtimeClock): ElapsedRealtimeClock

    @Binds
    @Singleton
    abstract fun bindAppLockCapability(implementation: AndroidAppLockCapability): AppLockCapability
}

@Module
@InstallIn(SingletonComponent::class)
object AndroidAppLockProviders {
    @Provides
    @Singleton
    fun provideBiometricManager(
        @ApplicationContext context: Context,
    ): BiometricManager = BiometricManager.from(context)
}

@Singleton
class AndroidElapsedRealtimeClock
    @Inject
    constructor() : ElapsedRealtimeClock {
        override fun nowMillis(): Long = SystemClock.elapsedRealtime()
    }

@Singleton
class AndroidAppLockCapability
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val biometricManager: BiometricManager,
    ) : AppLockCapability {
        override fun canAuthenticate(): Boolean {
            val biometricResult =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    biometricManager.canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                    )
                } else {
                    biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                }
            val deviceIsSecure =
                context.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true
            return biometricResult == BiometricManager.BIOMETRIC_SUCCESS || deviceIsSecure
        }
    }
