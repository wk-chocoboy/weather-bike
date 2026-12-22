package fr.bikeweather

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import kotlin.math.roundToInt

internal fun previewTick(ms: Long, compact: Boolean) = ms * (if (compact) 24 else 25) / 1000

@Composable
internal fun StoryLive(story: Story, photo: Bitmap?, compact: Boolean, running: Boolean,
                       modifier: Modifier, paused: Boolean = false, replay: Int = 0) {
    val context = LocalContext.current
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    val owner = LocalLifecycleOwner.current
    var renderer by remember(story, photo) { mutableStateOf<StoryOverlay?>(null) }
    var failed by remember(story, photo) { mutableStateOf(false) }
    LaunchedEffect(story, photo) {
        try {
            renderer = withContext(Dispatchers.Default) { storyRenderer(context, story, photo, true, compact) }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    Box(modifier.aspectRatio(if (compact) 360f/136 else 9f/16)
        .clip(MaterialTheme.shapes.large).background(Ink), contentAlignment = Alignment.Center) {
        val scene = renderer
        if (failed) Text(stringResource(R.string.error_export), color = androidx.compose.ui.graphics.Color.White)
        else if (scene == null) CircularProgressIndicator()
        else {
            var elapsed by remember(scene, replay) { mutableLongStateOf(0L) }
            LaunchedEffect(scene, owner, focused, running, paused, replay) {
                if (focused && running && !paused) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    // Suivre l’écran sans accumuler le retard des images coûteuses.
                    val origin = withFrameMillis { it } - elapsed
                    while (isActive) {
                        val ms = (withFrameMillis { it } - origin) % (if (compact) 60_000L else 12_000L)
                        if (previewTick(ms, compact) != previewTick(elapsed, compact)) {
                            // Le pédalage de la miniature continue au-delà de la boucle vidéo.
                            elapsed = ms
                        }
                    }
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                drawImage(scene.getBitmap(elapsed * 1000).asImageBitmap(),
                    dstSize = IntSize(size.width.roundToInt(),size.height.roundToInt()))
            }
        }
    }
}
