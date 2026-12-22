package fr.bikeweather

import android.util.LruCache
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.logging.Level
import java.util.logging.Logger

// Cycle Lottie initial de 2 s, accéléré de 10 % sans arrondir chaque tour.
internal object Pedaling {
    const val CYCLES = 11
    const val PERIOD_MS = 20_000
    private const val PERIOD_US = PERIOD_MS * 1000L
    fun phase(timeUs: Long) = ((timeUs % PERIOD_US) * CYCLES % PERIOD_US) / PERIOD_US.toFloat()
}

@Composable
internal fun AnimatedRide(hour: Hour, advice: Advice?, modifier: Modifier) {
    if (advice == null) Image(painterResource(hour.icon()),null,modifier)
    else AvatarRide(hour.scene(advice.wear),modifier)
}

@Composable
internal fun AvatarRide(scene: RideScene, modifier: Modifier, avatar: Avatar = LocalAvatar.current) {
    val assets = LocalContext.current.assets
    // Une seule horloge, même pendant le changement de tenue ou de créneau.
    val progress = rememberInfiniteTransition(label = "Trajet").animateFloat(
        0f, Pedaling.CYCLES.toFloat(), infiniteRepeatable(tween(Pedaling.PERIOD_MS, easing = LinearEasing)), label = "Pédalage"
    )
    // Garder les trois derniers dessins sur cet écran évite de relire les calques
    // et de reconstruire le dessin lors des allers-retours entre deux horaires.
    val recent = remember(assets,avatar) { LruCache<RideScene, LottieDrawable>(3) }
    val animation = rememberRideDrawable(scene,avatar) { next ->
        recent.get(next) ?: run {
            val composition = withContext(Dispatchers.IO) {
                val json = next.avatarJson(avatar) { assets.open("ride/$it.json").bufferedReader().use { r -> r.readText() } }
                val result = LottieCompositionFactory.fromJsonStringSync(json, "ride:$next:${avatar.id}")
                result.value ?: throw IllegalStateException("Composition invalide", result.exception)
            }
            LottieDrawable().apply { setComposition(composition) }.also { recent.put(next, it) }
        }
    }
    if (animation == null) Spacer(modifier)
    else Canvas(modifier) {
        val width = minOf(size.width, size.height * 723 / 582).toInt()
        val height = width * 582 / 723
        val x = (size.width.toInt() - width) / 2
        val y = (size.height.toInt() - height) / 2
        animation.setBounds(x, y, x + width, y + height)
        animation.progress = progress.value % 1f
        drawIntoCanvas { animation.draw(it.nativeCanvas) }
    }
}

/**
 * La clé relance uniquement le chargement. L’état reste en place pour que le dessin
 * précédent continue de pédaler jusqu’au remplacement, même lors d’un balayage rapide.
 * Une annulation ne doit jamais déclencher l’image de secours.
 */
@Composable
internal fun rememberRideDrawable(
    scene: RideScene?,
    avatar: Avatar = Avatar(),
    load: suspend (RideScene) -> LottieDrawable
): LottieDrawable? = produceState<LottieDrawable?>(null, scene, avatar) {
    value = try {
        scene?.let { load(it) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.getLogger("Ride").log(Level.WARNING, "Animation indisponible", e)
        null
    }
}.value
