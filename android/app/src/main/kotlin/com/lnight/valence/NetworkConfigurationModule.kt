package com.lnight.valence

import com.lnight.valence.core.network.http.NetworkConfiguration
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object NetworkConfigurationModule {
    @Provides
    @Singleton
    fun provideNetworkConfiguration(): NetworkConfiguration {
        val pins =
            BuildConfig.API_CERTIFICATE_PINS
                .takeIf(String::isNotBlank)
                ?.split(';')
                ?.associate { entry ->
                    val (host, encodedPins) = entry.split('=', limit = 2)
                    require(host.isNotBlank())
                    val pinSet = encodedPins.split(',').filter(String::isNotBlank).toSet()
                    require(pinSet.isNotEmpty() && pinSet.all { it.startsWith("sha256/") })
                    host to pinSet
                }.orEmpty()
        return NetworkConfiguration(BuildConfig.API_BASE_URL, pins)
    }
}
