package fr.bikeweather

import androidx.core.graphics.createBitmap
import androidx.annotation.StringRes
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import com.airbnb.lottie.LottieComposition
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
internal enum class StoryMessage(@StringRes private val titleRes: Int, @StringRes private val hintRes: Int) {
    RIDE(R.string.story_ride, R.string.story_ride_hint),
    INVITE(R.string.story_invite, R.string.story_invite_hint),
    KIT(R.string.story_kit, R.string.story_kit_hint);

    val title get() = labelText(titleRes)
    val hint get() = labelText(hintRes)
}

internal data class Story(
    val date: String, val updated: Long, val stamp: String, val gear: List<Gear>, val frames: List<StoryFrame>,
    val distance: String, val departure: String, val photo: Uri? = null,
    val avatar: Avatar = Avatar(), val message: StoryMessage = StoryMessage.RIDE
) {
    val trip get() = frames.size == 3
    val headline = if (trip) labelText(R.string.story_planned, distance) else labelText(R.string.story_forecast)
    val outfit = gear.take(2).joinToString(" · ") { it.label }
    fun stageAt(us: Long) = (us / 4_000_000L).coerceIn(0L, frames.lastIndex.toLong()).toInt()
}

internal fun TripPlan.story(zone: ZoneId, updated: Long, clock: Long, metres: Double = 0.0) =
    makeStory(stops, requireNotNull(advice), zone, updated, clock, metres)

internal fun Hour.todayStory(advice: Advice, zone: ZoneId, updated: Long, clock: Long, current: Boolean) =
    makeStory(listOf(Passage(if (current && clock in time until time + 3600) clock else time, this)),
        advice, zone, updated, clock, null)

internal fun forecastStamp(updated: Long, clock: Long, zone: ZoneId) = when {
    updated <= 0 -> labelText(R.string.story_unknown_age)
    clock - updated !in 0..1799 -> labelText(R.string.story_stale, time(updated, zone, "dd/MM HH:mm"))
    else -> ""
}

private fun makeStory(stops: List<Passage>, advice: Advice, zone: ZoneId, updated: Long, clock: Long, metres: Double?): Story {
    val clothes = advice.wear
    val start = stops.first().instant
    val scenes = stops.mapIndexed { i, stop ->
        val h = stop.hour
        val title = listOf(labelText(R.string.common_departure), labelText(R.string.common_middle), labelText(R.string.common_arrival))[i] + " · " + time(stop.instant, zone, "dd/MM HH:mm")
        val temp = h?.temp?.let { labelText(R.string.common_celsius, it.roundToInt()) } ?: labelText(R.string.common_missing)
        val rain = h?.risk?.let { labelText(R.string.common_percent, it) } ?: labelText(R.string.common_missing)
        val wind = h?.wind?.let { labelText(R.string.common_speed, it) } ?: labelText(R.string.common_missing)
        StoryFrame(title, labelText(R.string.story_conditions, rain, wind), h?.scene(clothes),
            h?.daylight == false, h?.code in 71..77 || h?.code in 85..86, temp, time(stop.instant, zone) +
                if (time(stop.instant, zone, "yyyyMMdd") != time(start, zone, "yyyyMMdd")) labelText(R.string.story_next_day) else "")
    }
    requireNotNull(scenes.first().scene)
    val date = java.time.Instant.ofEpochSecond(start).atZone(zone)
        .format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", uiLocale))
        .replaceFirstChar { it.uppercaseChar() }
    return Story(date,
        updated, forecastStamp(updated, clock, zone), advice.highlights(), scenes,
        if (metres == null) "" else if (metres < 1000) labelText(R.string.common_metres, metres.roundToInt()) else labelText(R.string.story_kilometres, String.format(uiLocale, "%.1f", metres / 1000).removeSuffix(",0").removeSuffix(".0")),
        time(start, zone, "dd/MM/yyyy · HH:mm z"))
}

// Éviter de reconstruire le JSON entre aperçu et export du même avatar.
private val storyCompositions by lazy { LruCache<String, LottieComposition>(2) }

// Le rendu utilise ses propres instances Lottie, indépendantes de l’horloge Compose.
internal fun storyRenderer(context: Context, story: Story, photo: Bitmap?, preview: Boolean = false,
                          compact: Boolean = false): StoryOverlay {
    val scene = requireNotNull(story.frames.first().scene)
    // Garder uniquement la cycliste et le vélo. La météo couvre désormais tout le cadre.
    val key = "story:${scene.top}:${scene.bottom}:${story.avatar.id}"
    val composition = storyCompositions.get(key) ?: run {
        val json = scene.avatarJson(story.avatar) { name ->
            if (name.startsWith("sky_") || name.startsWith("fx_")) "[]"
            else context.assets.open("ride/$name.json").bufferedReader().use { it.readText() }
        }
        requireNotNull(LottieCompositionFactory.fromJsonStringSync(json, null).value)
            .also { storyCompositions.put(key, it) }
    }
    return StoryOverlay(story, LottieDrawable().apply { setComposition(composition) }, photo,
        if (!compact && story.message == StoryMessage.KIT) story.gear.map {
            requireNotNull(androidx.appcompat.content.res.AppCompatResources.getDrawable(context, it.illustration())).mutate()
        } else emptyList(), preview, compact)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun exportStory(context: Context, story: Story, photo: Bitmap?, timings: (Long,Long) -> Unit, progress: (Int) -> Unit): File {
    val startMs = SystemClock.elapsedRealtime()
    val dir = File(context.cacheDir,"story").apply { mkdirs() }
    val output = File.createTempFile("BW_",".mp4",dir)
    val source = File(context.cacheDir,output.nameWithoutExtension+".png")
    var ready = false
    var engine: Transformer? = null
    try {
        val overlay = withContext(Dispatchers.IO) {
            dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis()-86400000 }?.forEach { it.delete() }
            val bg = createBitmap(720,1280,Bitmap.Config.ARGB_8888)
            bg.eraseColor(Color.WHITE)
            source.outputStream().use { check(bg.compress(Bitmap.CompressFormat.PNG,100,it)) }
            bg.recycle()
            storyRenderer(context, story, photo)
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

// Une seule vidéo par éditeur. Une application destinataire peut encore lire le fichier après fermeture.
internal class StoryVideoCache {
    private var last: Pair<Story, File>? = null
    fun clear() { last = null }
    fun store(story: Story, file: File) { last = story to file }
    fun find(story: Story) = last?.takeIf { it.first == story && it.second.length() > 0 }?.second
}
