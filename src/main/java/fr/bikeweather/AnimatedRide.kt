package fr.bikeweather

import android.util.Log
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AnimatedRide(hour: Hour, advice: Advice?, fallback: Int, modifier: Modifier) {
    val assets = LocalContext.current.assets
    val scene = advice?.let { hour.scene(it.wear) }
    // Une seule horloge, même pendant le changement de tenue ou de créneau.
    val progress = rememberInfiniteTransition(label = "Trajet").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "Pédalage"
    )
    key(scene) {
        val drawable by produceState<LottieDrawable?>(null) {
            if (scene == null) return@produceState
            val composition = withContext(Dispatchers.IO) {
                try {
                    val json = scene.json { assets.open("ride/$it.json").bufferedReader().use { r -> r.readText() } }
                    val result = LottieCompositionFactory.fromJsonStringSync(json, "ride:$scene")
                    result.value ?: throw IllegalStateException("Composition invalide", result.exception)
                } catch (e: Exception) {
                    Log.w("Ride", "Illustration de secours", e)
                    null
                }
            }
            if (composition != null) value = LottieDrawable().apply { setComposition(composition) }
        }
        val animation = drawable
        if (animation == null) Image(painterResource(fallback), null, modifier)
        else Canvas(modifier) {
            val width = minOf(size.width, size.height * 723 / 582).toInt()
            val height = width * 582 / 723
            val x = (size.width.toInt() - width) / 2
            val y = (size.height.toInt() - height) / 2
            animation.setBounds(x, y, x + width, y + height)
            animation.progress = progress.value
            drawIntoCanvas { animation.draw(it.nativeCanvas) }
        }
    }
}
