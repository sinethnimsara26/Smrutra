package com.smrutra.app

import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ActivityScenario
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Test

class VictoryRetentionTest {
    @Test fun finishDropsTransitionsButPreservesRestAndSkipsReplayOnRestore() {
        val state = AtomicReference<VictoryArt>()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val clock = mutableStateOf(0f)
            fun awaitFrameSet(ready: (VictoryArt) -> Boolean) {
                val deadline = SystemClock.uptimeMillis() + 8000
                while (SystemClock.uptimeMillis() < deadline) {
                    var found = false
                    scenario.onActivity { found = state.get()?.let(ready) == true }
                    if (found) return
                    SystemClock.sleep(30)
                }
                fail("Timed out waiting for finish art")
            }
            scenario.onActivity { activity ->
                activity.setContent {
                    val art = rememberVictoryArt(240, false, clock)
                    state.set(art)
                    RecognitionGuide("celebrate", 240, false, true, clock, art)
                }
            }
            awaitFrameSet { it.rest != null && it.bridges.size == 13 }
            val art = state.get()
            val rest = requireNotNull(art.rest)
            val bytes = rest.allocationByteCount + requireNotNull(art.sheet).allocationByteCount +
                art.bridges.values.sumOf { it.asAndroidBitmap().allocationByteCount }
            scenario.onActivity { clock.value = REWARD_END_MS.toFloat() }
            awaitFrameSet { it.settled && it.sheet == null && it.bridges.isEmpty() }
            assertSame(rest, state.get().rest)
            assertTrue(rest.allocationByteCount * 2 < bytes)
            android.util.Log.i("VictoryRetention", "bitmap bytes " + bytes + " to " + rest.allocationByteCount)
            scenario.onActivity { activity ->
                activity.setContent {
                    val restored = rememberVictoryArt(240, false, clock)
                    state.set(restored)
                    RecognitionGuide("celebrate", 240, false, true, clock, restored)
                }
            }
            awaitFrameSet { it !== art && it.rest != null }
            assertTrue(state.get().settled)
            assertNull(state.get().sheet)
            assertTrue(state.get().bridges.isEmpty())
        }
    }
}
