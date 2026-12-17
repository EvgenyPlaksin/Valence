package com.lnight.valence.core.network.http

import com.lnight.valence.core.network.websocket.AuthenticatedSocketApi
import com.lnight.valence.core.network.websocket.AuthenticatedSocketApiImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class NetworkApiModule {
    @Binds
    abstract fun bindAnonymousAuthApi(implementation: AnonymousAuthApiImpl): AnonymousAuthApi

    @Binds
    abstract fun bindSenderCertificateApi(implementation: SenderCertificateApiImpl): SenderCertificateApi

    @Binds
    abstract fun bindKeyManagementApi(implementation: KeyManagementApiImpl): KeyManagementApi

    @Binds
    abstract fun bindAnonymousDeliveryApi(implementation: AnonymousDeliveryApiImpl): AnonymousDeliveryApi

    @Binds
    abstract fun bindBlobApi(implementation: BlobApiImpl): BlobApi

    @Binds
    abstract fun bindPreKeyApi(implementation: PreKeyApiImpl): PreKeyApi

    @Binds
    abstract fun bindAuthenticatedSocketApi(implementation: AuthenticatedSocketApiImpl): AuthenticatedSocketApi
}
