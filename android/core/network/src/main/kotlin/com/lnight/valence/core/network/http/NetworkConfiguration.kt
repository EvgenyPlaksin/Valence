package com.lnight.valence.core.network.http

data class NetworkConfiguration(
    val baseUrl: String,
    val certificatePins: Map<String, Set<String>>,
)
