package com.lnight.valence

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.lnight.valence.core.model.repository.InboundConnectionController
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import com.lnight.valence.notifications.LocalNotificationCoordinator
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ValenceApplication :
    Application(),
    Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var outboundWorkScheduler: OutboundWorkScheduler

    @Inject
    lateinit var inboundConnectionController: InboundConnectionController

    @Inject
    lateinit var localNotificationCoordinator: LocalNotificationCoordinator

    @Inject
    internal lateinit var backgroundDeliveryCoordinator: BackgroundDeliveryCoordinator

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        outboundWorkScheduler.scheduleNow()
        inboundConnectionController.start()
        localNotificationCoordinator.start()
        backgroundDeliveryCoordinator.start()
    }
}
