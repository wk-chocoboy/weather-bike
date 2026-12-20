package fr.bikeweather

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

// Cache par lieu et par échéance. Seule la dernière grille HD est conservée
// sur disque, dans le cache privé de l'application.
class RadarData(private val directory: File) {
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
