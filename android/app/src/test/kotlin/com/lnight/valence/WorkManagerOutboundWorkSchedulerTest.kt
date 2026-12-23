package com.lnight.valence

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.impl.utils.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.lnight.valence.core.common.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class WorkManagerOutboundWorkSchedulerTest {
    @Test
    fun reschedulingDelayedDrainDoesNotCancelExistingWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration
                .Builder()
                .setExecutor(SynchronousExecutor())
                .setTaskExecutor(SynchronousExecutor())
                .build(),
        )
        val scheduler =
            WorkManagerOutboundWorkScheduler(
                context,
                object : Clock {
                    override fun nowMillis(): Long = 1_000L
                },
            )

        scheduler.scheduleAt(60_000L)
        scheduler.scheduleAt(120_000L)

        val workInfos =
            WorkManager
                .getInstance(context)
                .getWorkInfosForUniqueWork("valence-outbound-drain-scheduled")
                .get()

        assertEquals(2, workInfos.size)
        assertTrue(workInfos.none { it.state == WorkInfo.State.CANCELLED })
        assertTrue(workInfos.any { it.state == WorkInfo.State.ENQUEUED })
        assertTrue(workInfos.any { it.state == WorkInfo.State.BLOCKED })
    }
}
