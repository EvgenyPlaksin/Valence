package com.lnight.valence.core.network.http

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
    abstract fun bindPreKeyApi(implementation: PreKeyApiImpl): PreKeyApi
}
