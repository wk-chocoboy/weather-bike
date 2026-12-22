package fr.bikeweather

import androidx.annotation.StringRes
import kotlin.math.*

internal const val RADAR_FEED = "https://api.rainviewer.com/public/weather-maps.json"
internal const val PROJECTION_MINUTES = 20

// Les images sont ordonnées. Ne jamais extrapoler d’une ancienne paire en sautant
// une observation plus récente, même si les tuiles de celle-ci sont indisponibles.
internal fun motionPair(frames: List<Frame>, stamp: Long): Pair<Frame, Frame>? {
    val latest = frames.lastOrNull() ?: return null
    if (stamp - latest.time !in 0 until PROJECTION_MINUTES * 60L) return null
    val previous = frames.findLast { it.time == latest.time - 600 } ?: return null
    return previous to latest
}

// Instants radar et cumuls du modèle sont distingués jusque dans la légende.
// Le temps du curseur est borné à la fenêtre, sans modifier la durée du cumul.
sealed class RadarStep(val time: Long) {
    class Observed(val frame: Frame) : RadarStep(frame.time)
    class Projected(val frame: Frame, val minutes: Int) : RadarStep(frame.time + minutes * 60L) {
        init { require(minutes in 1..PROJECTION_MINUTES) }
    }
    class Model(time: Long, val index: Int) : RadarStep(time)
}

/**
 * L’index 0 correspond au premier cran de chaque boucle. Les indices suivants sont des
 * décalages depuis maintenant, indépendants du nombre de mesures reçues.
 */
internal enum class RadarWindow(@StringRes private val labelRes: Int, val minutes: Int, val lastIndex: Int) {
    HALF_HOUR(R.string.radar_half_hour, 5, 7), HOUR(R.string.radar_hour, 10, 7), DAY(R.string.radar_day, 60, 25);

    val label get() = labelText(labelRes)
    val stepLabel get() = if (minutes == 60) labelText(R.string.radar_hour) else labelText(R.string.common_minutes, minutes)
    fun timeAt(center: Long, index: Int) = center + (index - NOW) * minutes * 60L
    fun next(index: Int) = if (index >= lastIndex) 0 else index + 1

    // Une mesure n’est affichée que sous son heure réelle. Sinon on utilise
    // le modèle couvrant le repère, sans déplacer les autres crans du curseur.
    fun timeline(center: Long, history: List<Frame>, motionFrom: Long?,
                 forecast: List<RainInterval>): List<RadarStep?> {
        val latest = history.lastOrNull { it.time <= center }
        return List(lastIndex + 1) { index ->
            val time = timeAt(center, index)
            val observed = if (this != DAY && time <= center) history.find { it.time == time } else null
            val age = latest?.let { time - it.time }
            when {
                observed != null -> RadarStep.Observed(observed)
                this != DAY && index >= NOW && latest != null && latest.time == motionFrom &&
                    age != null && age in 60..PROJECTION_MINUTES * 60L && age % 60 == 0L ->
                    RadarStep.Projected(latest, (age / 60).toInt())
                else -> forecast.indexOfFirst { time in it.start until it.end }
                    .takeIf { it >= 0 }?.let { RadarStep.Model(time, it) }
            }
        }
    }

    companion object { const val NOW = 1 }
}

/**
 * Estimation visuelle entre les milieux de deux quarts d’heure voisins.
 * On conserve l’unité des grilles (mm par 15 min) pour la palette et on affiche
 * une intensité en mm/h. Aucun cumul à 5 min n’est déduit de ces images.
 */
fun RadarStep.Model.estimate(quarters: List<RainInterval>): RainInterval {
    val current = quarters[index]
    val offset = time - (current.start + current.end) / 2
    if (offset == 0L) return current
    val other = quarters.getOrNull(index + offset.sign) ?: return current
    if (abs(other.start - current.start) != 900L) return current
    val fraction = abs(offset) / 900.0
    fun blend(a: List<Double?>, b: List<Double?>) = a.zip(b) { x, y ->
        if (x == null || y == null) null else x + (y - x) * fraction
    }
    return current.copy(amounts = blend(current.amounts, other.amounts),
        clouds = blend(current.clouds, other.clouds),
        hd = current.hd?.interpolate(other.hd, fraction))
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

    fun lon(x: Number) = (left + x.toDouble()) * 360.0 / WORLD - 180
    fun lat(y: Number) = Math.toDegrees(atan(sinh(PI * (1 - 2.0 * (top + y.toDouble()) / WORLD))))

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

    /** Suivre d’abord les contours des échos. Dans une zone entièrement pluvieuse
     * l’opacité peut être uniforme alors que la luminosité des échos évolue.
     * Le second essai garde les mêmes seuils de contraste et de corrélation.
     */
    fun motion(before: IntArray, after: IntArray): Motion? {
        val edges = correlate(before, after)
        if (edges != null) return edges
        // Sans pluie sur le repère, ne pas chercher à déplacer du bruit résiduel.
        if (after.none { it ushr 24 >= 128 }) return null
        return correlate(brightness(before), brightness(after))
    }

    /** Moyenne locale 9 × 9 (environ 3,6 km à Paris) pour mesurer le déplacement
     * d’ensemble sans suivre les petites fluctuations internes. Les pixels affichés
     * conservent leur résolution originale. Sommes cumulées pour un coût linéaire. */
    private fun brightness(pixels: IntArray): IntArray {
        val stride = PATCH + 1
        val sums = IntArray(stride * stride)
        for (y in 0 until PATCH) {
            var row = 0
            for (x in 0 until PATCH) {
                val argb = pixels[y * PATCH + x]
                val light = (77 * (argb shr 16 and 255) + 150 * (argb shr 8 and 255) +
                    29 * (argb and 255)) shr 8
                row += light * (argb ushr 24) / 255
                val i = y * stride + x + 1
                sums[i + stride] = sums[i] + row
            }
        }
        val signal = IntArray(pixels.size)
        for (y in 4 until PATCH - 4) for (x in 4 until PATCH - 4) {
            val a = (y - 4) * stride + x - 4
            val b = a + 9 * stride
            val sum = sums[b + 9] - sums[b] - sums[a + 9] + sums[a]
            signal[y * PATCH + x] = ((sum + 40) / 81) shl 24
        }
        return signal
    }

    // Corrélation normalisée du canal de poids fort, limitée à 10 km en 10 min.
    private fun correlate(before: IntArray, after: IntArray): Motion? {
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
