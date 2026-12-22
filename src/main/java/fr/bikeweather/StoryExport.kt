package fr.bikeweather

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.SystemClock
import com.airbnb.lottie.model.LottieCompositionCache
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.transformer.*
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import java.io.File
import java.time.ZoneId
import kotlinx.coroutines.*
import kotlin.math.roundToInt

internal data class StoryFrame(val title: String, val weather: String, val scene: RideScene?, val night: Boolean, val snow: Boolean, val temperature: String, val localTime: String)
internal data class Story(val date: String, val stamp: String, val outfit: String, val frames: List<StoryFrame>, val distance: String, val photo: Uri? = null, val avatar: Avatar = Avatar()) {
    val headline get() = "Sortie prévue · $distance"
}

internal fun TripPlan.story(zone: ZoneId, updated: Long, clock: Long, metres: Double = 0.0): Story {
    val clothes = requireNotNull(advice).wear
    val start = stops.first().instant
    val stamp = when {
        updated <= 0 -> "Actualisation inconnue"
        clock - updated !in 0..1799 -> "Prévisions anciennes · " + time(updated, zone, "dd/MM HH:mm")
        else -> ""
    }
    val scenes = stops.mapIndexed { i, stop ->
        val h = stop.hour
        val title = listOf("Départ", "Mi-parcours", "Arrivée")[i] + " · " + time(stop.instant, zone, "dd/MM HH:mm")
        val temp = h?.temp?.let { "${it.roundToInt()} °C" } ?: "—"
        val rain = h?.risk?.let { "$it %" } ?: "—"
        val wind = h?.wind?.let { "$it km/h" } ?: "—"
        StoryFrame(title, "Pluie $rain · Vent $wind", h?.scene(clothes),
            h?.daylight == false, h?.code in 71..77 || h?.code in 85..86, temp, time(stop.instant, zone) +
                if (time(stop.instant, zone, "yyyyMMdd") != time(start, zone, "yyyyMMdd")) " +1j" else "")
    }
    val first = requireNotNull(scenes.first().scene)
    val date = java.time.Instant.ofEpochSecond(start).atZone(zone)
        .format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.FRANCE))
        .replaceFirstChar { it.uppercaseChar() }
    return Story(date,
        stamp, first.top.label + " · " + first.bottom.label, scenes,
        if (metres < 1000) "${metres.roundToInt()} m" else String.format(java.util.Locale.FRANCE, "%.1f", metres / 1000).removeSuffix(",0") + " km")
}

// Le rendu utilise ses propres instances Lottie, indépendantes de l’horloge Compose.
internal suspend fun exportStory(context: Context, story: Story, timings: (Long,Long) -> Unit, progress: (Int) -> Unit): File {
    val startMs = SystemClock.elapsedRealtime()
    val dir = File(context.cacheDir,"story").apply { mkdirs() }
    val output = File.createTempFile("BW_",".mp4",dir)
    val source = File(context.cacheDir,output.nameWithoutExtension+".png")
    var ready = false
    var engine: Transformer? = null
    try {
        val overlay = withContext(Dispatchers.IO) {
            dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis()-86400000 }?.forEach { it.delete() }
            val bg = Bitmap.createBitmap(720,1280,Bitmap.Config.ARGB_8888)
            bg.eraseColor(Color.WHITE)
            source.outputStream().use { check(bg.compress(Bitmap.CompressFormat.PNG,100,it)) }
            bg.recycle()
            val scene = requireNotNull(story.frames.first().scene)
            // Garder uniquement la cycliste et le vélo. La météo couvre désormais tout le cadre.
            val key = "story:${scene.top}:${scene.bottom}:${story.avatar.id}"
            val composition = LottieCompositionCache.getInstance().get(key) ?: run {
                val json = scene.avatarJson(story.avatar) { name ->
                    if (name.startsWith("sky_") || name.startsWith("fx_")) "[]"
                    else context.assets.open("ride/$name.json").bufferedReader().use { it.readText() }
                }
                requireNotNull(LottieCompositionFactory.fromJsonStringSync(json,key).value)
            }
            StoryOverlay(story, LottieDrawable().apply { setComposition(composition) },
                story.photo?.let { storyPhoto(context,it) })
        }
        val media = MediaItem.Builder().setUri(Uri.fromFile(source)).setImageDurationMs(12000).build()
        val item = EditedMediaItem.Builder(media).setFrameRate(30)
            .setEffects(Effects(emptyList(),listOf(OverlayEffect(listOf(overlay))))).build()
        val done = CompletableDeferred<Unit>()
        val transformer = Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) { done.complete(Unit) }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    done.completeExceptionally(exportException)
                }
            }).build()
        engine = transformer
        val renderMs = SystemClock.elapsedRealtime()
        transformer.start(item,output.absolutePath)
        val holder = ProgressHolder()
        withTimeout(120000) {
            while (!done.isCompleted) {
                delay(250)
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) progress(holder.progress)
            }
            done.await()
        }
        check(output.length()>0)
        timings(renderMs-startMs,SystemClock.elapsedRealtime()-renderMs)
        ready = true
        return output
    } finally {
        if (!ready) {
            runCatching { engine?.cancel() }
            output.delete()
        }
        source.delete()
    }
}
