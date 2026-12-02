package com.lnight.valence.core.network.http

import com.lnight.valence.core.common.DispatcherProvider
import kotlinx.coroutines.withContext
import okhttp3.CertificatePinner
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val HTTP_UNAUTHORIZED = 401

@Singleton
internal class ValenceHttpClients
    @Inject
    constructor(
        configuration: NetworkConfiguration,
    ) {
        private val baseUrl: HttpUrl =
            requireNotNull(configuration.baseUrl.toHttpUrlOrNull())
                .also { require(it.scheme == "https" || it.host in DEBUG_LOCAL_HOSTS) }
        private val pinner =
            CertificatePinner
                .Builder()
                .apply {
                    configuration.certificatePins.forEach { (host, pins) ->
                        add(host, *pins.toTypedArray())
                    }
                }.build()

        val anonymous =
            OkHttpClient
                .Builder()
                .certificatePinner(pinner)
                .followRedirects(false)
                .followSslRedirects(false)
                .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()

        val authenticated =
            OkHttpClient
                .Builder()
                .certificatePinner(pinner)
                .followRedirects(false)
                .followSslRedirects(false)
                .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()

        fun url(path: String): HttpUrl = requireNotNull(baseUrl.resolve(path))

        private companion object {
            val DEBUG_LOCAL_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")
            const val CALL_TIMEOUT_SECONDS = 30L
        }
    }

internal sealed interface RawHttpResult {
    data class Response(
        val response: okhttp3.Response,
    ) : RawHttpResult

    data object RejectedAuthorization : RawHttpResult

    data object Unauthorized : RawHttpResult

    data object TransportFailure : RawHttpResult
}

@Singleton
internal class AnonymousRequestExecutor
    @Inject
    constructor(
        private val clients: ValenceHttpClients,
        private val dispatchers: DispatcherProvider,
    ) {
        @Suppress("ReturnCount")
        suspend fun execute(request: Request): RawHttpResult {
            if (request.header("Authorization") != null) return RawHttpResult.RejectedAuthorization
            return perform(clients.anonymous, request)
        }

        @Suppress("SwallowedException")
        private suspend fun perform(
            client: OkHttpClient,
            request: Request,
        ): RawHttpResult =
            withContext(dispatchers.io) {
                try {
                    RawHttpResult.Response(client.newCall(request).execute())
                } catch (failure: IOException) {
                    RawHttpResult.TransportFailure
                }
            }
    }

@Singleton
internal class AuthenticatedRequestExecutor
    @Inject
    constructor(
        private val clients: ValenceHttpClients,
        private val tokenProvider: AuthenticatedTokenProvider,
        private val dispatchers: DispatcherProvider,
    ) {
        @Suppress("ReturnCount")
        suspend fun execute(request: (String) -> Request): RawHttpResult {
            val token = tokenProvider.token() ?: return RawHttpResult.Unauthorized
            val first = perform(request(token))
            if (first !is RawHttpResult.Response || first.response.code != HTTP_UNAUTHORIZED) return first
            first.response.close()
            val refreshed = tokenProvider.refreshAfterUnauthorized(token) ?: return RawHttpResult.Unauthorized
            return perform(request(refreshed))
        }

        @Suppress("SwallowedException")
        private suspend fun perform(request: Request): RawHttpResult =
            withContext(dispatchers.io) {
                try {
                    RawHttpResult.Response(clients.authenticated.newCall(request).execute())
                } catch (failure: IOException) {
                    RawHttpResult.TransportFailure
                }
            }
    }

internal fun Request.Builder.jsonBody(body: String): Request.Builder = post(body.toRequestBody(JSON_MEDIA_TYPE))

internal fun Request.Builder.putJsonBody(body: String): Request.Builder = put(body.toRequestBody(JSON_MEDIA_TYPE))

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
