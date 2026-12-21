package fr.bikeweather

import kotlin.math.*

// Instants radar et cumuls du modèle sont distingués jusque dans la légende.
// Le temps du curseur est borné à la fenêtre, sans modifier la durée du cumul.
sealed class RadarStep(val time: Long) {
    class Observed(val frame: Frame) : RadarStep(frame.time)
    class Projected(val frame: Frame, val minutes: Int) : RadarStep(frame.time + minutes * 60L) {
        init { require(minutes == 10 || minutes == 20) }
    }
    class Model(time: Long, val index: Int) : RadarStep(time)
}

/**
 * Fusionne des observations triées et des cumuls de modèle autour de [center].
 * [motionFrom] doit identifier la dernière observation. Les échéances +10 et +20 min
 * partent de cette observation. Le délai de publication réduit donc le temps restant.
 */
fun twoHours(center: Long, history: List<Frame>, motionFrom: Long?,
             forecast: List<RainInterval>): List<RadarStep> = buildList {
    val latest = history.lastOrNull { it.time <= center }
    history.filter { it.time in center - 3600..center }.forEach { add(RadarStep.Observed(it)) }
    var cutoff = center
    if (latest != null && motionFrom == latest.time) {
        for (minutes in listOf(10, 20)) {
            val projection = RadarStep.Projected(latest, minutes)
            if (projection.time > center) {
                add(projection)
                cutoff = projection.time
            }
        }
    }
    forecast.forEachIndexed { index, interval ->
        if (interval.end > cutoff && interval.start < center + 3600) {
            add(RadarStep.Model(minOf(interval.end, center + 3600), index))
        }
    }
}

const val PATCH = 192
private const val TILE = 512
private const val WORLD = TILE * 128 // RainViewer, zoom 7
/** Déplacement en pixels par dix minutes, positif vers la droite et vers le bas de la tuile. */
data class Motion(val dx: Int, val dy: Int)

// Carré centré sur le départ, y compris si celui-ci est à cheval sur des tuiles.
class RadarPatch(place: Place) {
    private val left = floor((place.lon + 180) * WORLD / 360).toInt() - PATCH / 2
    private val top = floor((1 - asinh(tan(Math.toRadians(place.lat))) / PI) * WORLD / 2).toInt() - PATCH / 2
    private val metersPerPixel = 40075016.68 * cos(Math.toRadians(place.lat)) / WORLD

    fun lon(x: Int) = (left + x) * 360.0 / WORLD - 180
    fun lat(y: Int) = Math.toDegrees(atan(sinh(PI * (1 - 2.0 * (top + y) / WORLD))))

    /**
     * Assemble un extrait ARGB continu à partir des tuiles de 512 px demandées à [tile].
     * La lecture est injectable pour tester les raccords sans réseau ni dépendance Android.
     */
    fun read(frame: Frame, tile: (String) -> IntArray): IntArray {
        require(left >= 0 && top >= 0 && left + PATCH <= WORLD && top + PATCH <= WORLD)
        val pixels = IntArray(PATCH * PATCH)
        for (y in top / TILE..(top + PATCH - 1) / TILE) {
            for (x in left / TILE..(left + PATCH - 1) / TILE) {
                val url = frame.tiles.replace("{z}", "7").replace("{x}", "$x").replace("{y}", "$y")
                val source = tile(url)
                require(source.size == TILE * TILE)
                val first = max(left, x * TILE)
                val width = min(left + PATCH, (x + 1) * TILE) - first
                for (row in max(top, y * TILE) until min(top + PATCH, (y + 1) * TILE)) {
                    val offset = (row % TILE) * TILE + first % TILE
                    source.copyInto(pixels, (row - top) * PATCH + first - left, offset, offset + width)
                }
            }
        }
        return pixels
    }

    // Corrélation normalisée de l’opacité des échos autour du repère.
    // 10 km en 10 min au maximum, sans inventer un mouvement en zone sèche.
    fun motion(before: IntArray, after: IntArray): Motion? {
        val radius = (10000 / metersPerPixel).roundToInt().coerceIn(1, 32)
        val half = 45
        val count = (2 * half * 2 * half).toDouble()
        val range = PATCH / 2 - half until PATCH / 2 + half
        var sum = 0.0
        var squares = 0.0
        for (y in range) for (x in range) {
            val v = after[y * PATCH + x] ushr 24
            sum += v
            squares += v * v
        }
        val variance = squares - sum * sum / count
        if (variance < count * 100) return null
        // Seuil de ressemblance des images, sans interprétation en probabilité de pluie.
        var best = 0.65
        var motion: Motion? = null
        for (dy in -radius..radius) for (dx in -radius..radius) {
            if (dx * dx + dy * dy > radius * radius) continue
            var a = 0.0
            var aa = 0.0
            var ab = 0.0
            for (y in range) for (x in range) {
                val i = y * PATCH + x
                val u = before[i - dy * PATCH - dx] ushr 24
                a += u
                aa += u * u
                ab += u * (after[i] ushr 24)
            }
            val spread = aa - a * a / count
            if (spread < count * 100) continue
            val score = (ab - a * sum / count) / sqrt(spread * variance)
            if (score > best || (score == best && motion != null &&
                    dx * dx + dy * dy < motion.dx * motion.dx + motion.dy * motion.dy)) {
                best = score
                motion = Motion(dx, dy)
            }
        }
        return motion
    }
}
