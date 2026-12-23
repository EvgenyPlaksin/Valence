package com.lnight.valence.core.data

import com.lnight.valence.core.common.DispatcherProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.coroutines.CoroutineContext

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VoiceMemoPlayerTest {
    @Test
    fun playbackSpeedCanBeSelectedBeforeLoadingAndStartingAMemo() =
        runBlocking {
            val player = VoiceMemoPlayer(testDispatchers)

            assertEquals(1.5f, player.cycleSpeed().getOrThrow())
            assertEquals(1.5f, player.state.value.playbackSpeed)
            player.release()
            assertEquals(1.5f, player.state.value.playbackSpeed)
            assertEquals(2.0f, player.cycleSpeed().getOrThrow())
        }

    private companion object {
        val testDispatchers =
            object : DispatcherProvider {
                override val main: CoroutineContext = Dispatchers.Unconfined
                override val io: CoroutineContext = Dispatchers.Unconfined
                override val default: CoroutineContext = Dispatchers.Unconfined
            }
    }
}
