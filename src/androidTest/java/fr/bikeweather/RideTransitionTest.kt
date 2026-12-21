package fr.bikeweather

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airbnb.lottie.LottieDrawable
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RideTransitionTest {
    @get:Rule val ui = createComposeRule()

    @Test fun rapidSwipesKeepTheLastAnimationUntilTheNewOneIsReady() {
        val first = RideScene(Gear.SHELL, Gear.PANTS, 0, 0, 2)
        val current = mutableStateOf<RideScene?>(first)
        val pending = List(3) { CompletableDeferred<LottieDrawable>() }
        val frames = mutableListOf<LottieDrawable?>()
        ui.setContent {
            val shown = rememberRideDrawable(current.value) { pending[it.wind].await() }
            SideEffect { frames.add(shown) }
        }
        val original = ui.runOnIdle { LottieDrawable() }
        pending[0].complete(original)
        ui.runOnIdle {
            assertSame(original, frames.last())
            frames.clear()
            current.value = first.copy(wind = 1)
        }
        ui.runOnIdle {
            assertSame(original, frames.last())
            current.value = first.copy(wind = 2)
        }
        val latest = ui.runOnIdle {
            assertSame(original, frames.last())
            LottieDrawable()
        }
        pending[2].complete(latest)
        ui.runOnIdle {
            assertSame(latest, frames.last())
            pending[1].complete(LottieDrawable())
        }
        ui.runOnIdle {
            assertTrue(frames.all { it === original || it === latest })
            assertSame(latest, frames.last())
            current.value = null
        }
        ui.runOnIdle { assertNull(frames.last()) }
    }
}
