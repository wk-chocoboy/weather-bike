package fr.bikeweather

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

// Cache par lieu et par échéance. Seule la dernière grille HD est conservée
// sur disque, dans le cache privé de l'application.
class RadarData(private val directory: File) {
    val motion = RadarMotion()
    private val regional = mutableMapOf<Int, RainGrid>()
    private var hd: AromeForecast? = null
    private var expires = 0L
    private val lock = Mutex()
    private val requests = mutableListOf<Pair<Long, Int>>()

    // Le quota gratuit facture les points, même regroupés dans une URL.
    private fun reserve(points: Int): Long {
        val time = now()
        requests.removeAll { time - it.first >= 61 }
        if (requests.sumOf { it.second } + points > 590) return requests.first().first + 61 - time
        requests.add(time to points)
        return 0
    }

    /**
     * Le verrou regroupe les demandes concurrentes pour la même échelle.
     * Si le budget est épuisé, attendre hors du verrou puis vérifier à nouveau le cache.
     */
    suspend fun regional(area: Area): RainGrid {
        while (true) {
            val wait = lock.withLock {
                regional[area.stepKm]?.takeIf { it.isCurrent(area.place, now()) }?.let { return it }
                val seconds = reserve(SIDE * SIDE)
                if (seconds == 0L) {
                    val data = withContext(Dispatchers.IO) { parseGrid(fetch(area.url()), area, now()) }
                    regional[area.stepKm] = data
                    return data
                }
                seconds
            }
            delay(wait * 1000)
        }
    }

    /**
     * Essaie la mémoire, puis le dernier fichier HD privé, puis le réseau.
     * Hors domaine ou sans budget immédiat, renvoie null pour laisser la carte régionale visible.
     */
    suspend fun local(place: Place, first: Long): AromeForecast? = lock.withLock {
        val box = AromeBox.around(place) ?: return null
        hd?.takeIf { it.box == box && now() < expires }?.let { return it }
        val cache = File(directory, "arome-hd.json")
        val saved = withContext(Dispatchers.IO) {
            val stamp = cache.lastModified() / 1000
            if (now() - stamp in 0 until 10800) {
                runCatching { box.parse(cache.readText()) }.getOrNull()?.let { it to stamp }
            } else null
        }
        if (saved != null && saved.first.frames(first, 60).isNotEmpty()) {
            hd = saved.first
            expires = saved.second + 10800
            return hd
        }
        if (reserve(HD_POINTS) > 0) return null
        val data = withContext(Dispatchers.IO) {
            val raw = fetch(box.url())
            val parsed = box.parse(raw)
            require(parsed.frames(first, 60).isNotEmpty())
            runCatching { cache.writeText(raw) }
            parsed
        }
        hd = data
        expires = now() + 10800
        return data
    }
}

// Les tuiles utilisées pour la mesure sont indépendantes du chargement MapLibre.
// Un échec ici ne doit pas bloquer la lecture des observations ou des prévisions.
class Projection(val frame: Frame, val patch: RadarPatch, val motion: Motion, val pixels: IntArray)

class RadarMotion {
    private val lock = Mutex()
    private data class Sample(val place: Place, val frame: Frame, val pixels: IntArray)
    private data class Estimate(val sample: Sample, val previous: Frame, val result: Projection?)
    private var cached: Estimate? = null
    private val client = okhttp3.OkHttpClient.Builder().followRedirects(false)
        .callTimeout(10, java.util.concurrent.TimeUnit.SECONDS).build()

    private fun tile(url: String): IntArray {
        val request = okhttp3.Request.Builder().url(url)
            .header("User-Agent", "BikeWeather/0.1.6 (Android fr.bikeweather)").build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw Unavailable(response.code)
            val image = requireNotNull(android.graphics.BitmapFactory.decodeStream(response.body!!.byteStream()))
            try {
                require(image.width == 512 && image.height == 512)
                IntArray(512 * 512).also { image.getPixels(it, 0, 512, 0, 0, 512, 512) }
            } finally { image.recycle() }
        }
    }

    /**
     * Mesure sur deux observations voisines espacées de dix minutes. Le dernier extrait
     * devient le précédent à l’actualisation. Une mesure non concluante est également mémorisée.
     */
    suspend fun estimate(place: Place, history: List<Frame>): Projection? = lock.withLock {
        val current = history.lastOrNull() ?: return null
        val previous = history.getOrNull(history.lastIndex - 1) ?: return null
        if (current.time - previous.time != 600L || now() - current.time !in 0 until 1200) return null
        val prior = cached?.takeIf { it.sample.place == place }
        if (prior?.sample?.frame == current && prior.previous == previous) return prior.result
        val patch = RadarPatch(place)
        suspend fun read(frame: Frame) = withContext(Dispatchers.IO) {
            patch.read(frame) { url ->
                ensureActive()
                tile(url)
            }
        }
        val before = prior?.sample?.takeIf { it.frame == previous }?.pixels ?: read(previous)
        val after = read(current)
        val motion = withContext(Dispatchers.Default) { patch.motion(before, after) }
        val result = motion?.let { Projection(current, patch, it, after) }
        cached = Estimate(Sample(place, current, after), previous, result)
        result
    }
}
