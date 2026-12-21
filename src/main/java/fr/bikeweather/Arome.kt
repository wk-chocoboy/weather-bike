package fr.bikeweather

import org.json.JSONArray
import java.util.Locale
import kotlin.math.*

private const val MODEL = "meteofrance_arome_france_hd"
private const val SHORT = "${MODEL}_15min"
private const val COLS = 25
private const val ROWS = 17
const val HD_POINTS = ROWS * COLS

// Centièmes de degré, rangées du nord au sud. La cellule centrale est la plus
// proche du départ, même si celui-ci change légèrement à l'intérieur de la maille.
data class AromeBox(val lat: Int, val lon: Int) {
    companion object {
        fun around(place: Place): AromeBox? {
            val y = (place.lat * 100).roundToInt()
            val x = (place.lon * 100).roundToInt()
            // Limites du modèle, avec assez de marge pour toute la fenêtre.
            return if (y in 3758..5532 && x in -1188..1588) AromeBox(y, x) else null
        }
    }

    private fun latitude(i: Int) = lat + ROWS / 2 - i / COLS
    private fun longitude(i: Int) = lon + i % COLS - COLS / 2

    fun url(): String {
        fun coords(value: (Int) -> Int) = (0 until HD_POINTS).joinToString(",") {
            String.format(Locale.ROOT, "%.2f", value(it) / 100.0)
        }
        // Un seul appel multipoint. Les deux séries natives ont des horizons différents.
        return "https://api.open-meteo.com/v1/forecast?latitude=${coords(::latitude)}" +
            "&longitude=${coords(::longitude)}&cell_selection=nearest&models=$MODEL,$SHORT" +
            "&hourly=precipitation&forecast_hours=29&minutely_15=precipitation" +
            "&forecast_minutely_15=25&timeformat=unixtime&precipitation_unit=mm"
    }

    /**
     * Valide les coordonnées des 425 points et les unités avant de réunir les séries.
     * La série au quart d’heure peut manquer alors que les cumuls horaires restent exploitables.
     */
    fun parse(raw: String): AromeForecast {
        val rows = JSONArray(raw)
        require(rows.length() == HD_POINTS)
        for (i in 0 until HD_POINTS) {
            val point = rows.getJSONObject(i)
            require(abs(point.getDouble("latitude") * 100 - latitude(i)) < 0.01)
            require(abs(point.getDouble("longitude") * 100 - longitude(i)) < 0.01)
        }
        fun read(key: String, model: String, step: Long): Map<Long, DoubleArray> {
            val field = "precipitation_$model"
            val times = rows.getJSONObject(0).getJSONObject(key).getJSONArray("time")
            val ends = List(times.length()) { times.getLong(it) }
            require(ends.isNotEmpty() && ends.first() % step == 0L)
            require(ends.zipWithNext().all { (a, b) -> b - a == step })
            val values = Array(ends.size) { DoubleArray(HD_POINTS) }
            for (i in 0 until HD_POINTS) {
                val point = rows.getJSONObject(i)
                require(point.getJSONObject("${key}_units").getString(field) == "mm")
                val series = point.getJSONObject(key)
                val stamps = series.getJSONArray("time")
                val mm = series.getJSONArray(field)
                for (j in ends.indices) {
                    require(stamps.getLong(j) == ends[j])
                    values[j][i] = (mm.opt(j) as? Number)?.toDouble() ?: Double.NaN
                }
            }
            // Une échéance incomplète ne doit jamais peindre une zone inconnue comme sèche.
            return ends.zip(values.asList()).toMap().filterValues { fieldValues ->
                fieldValues.all { it.isFinite() && it >= 0 }
            }
        }
        val hourly = read("hourly", MODEL, 3600)
        val short = if (rows.getJSONObject(0).has("minutely_15")) {
            try { read("minutely_15", SHORT, 900) }
            catch (_: org.json.JSONException) { emptyMap() }
            catch (_: IllegalArgumentException) { emptyMap() }
        } else emptyMap()
        return AromeForecast(this, hourly, short)
    }
}

/**
 * Séries locales indexées par fin de cumul en secondes Unix. Chaque tableau représente
 * une échéance complète de la même fenêtre. Les durées disponibles dépendent de la simulation.
 */
class AromeForecast(
    val box: AromeBox,
    private val hourly: Map<Long, DoubleArray>,
    private val quarters: Map<Long, DoubleArray>
) {
    // Séries natives uniquement. Les créneaux manquants utilisent la grille régionale.
    fun hour(start: Long) = hourly[start + 3600]?.let { AromeFrame(box, start, start + 3600, it) }

    fun quarter(start: Long) = quarters[start + 900]?.let { AromeFrame(box, start, start + 900, it) }

    // Les cumuls sont horodatés à la fin de chaque intervalle. Basculer à l'heure
    // pleine évite de doubler ou de fractionner arbitrairement un cumul horaire.
    fun frames(first: Long, minutes: Int): List<AromeFrame> {
        require(minutes in listOf(15, 30, 60))
        val frames = mutableListOf<AromeFrame>()
        val step = minutes * 60L
        var hour = first / 3600 * 3600
        var detailed = minutes < 60
        while (hour < first + 86400) {
            val end = hour + 3600
            val start = max(hour, first / step * step)
            // Après le premier trou, rester en pas horaire pour éviter des allers-retours entre modèles.
            detailed = detailed && (start + 900..end step 900L).all { it in quarters }
            if (detailed) {
                for (from in start until end step step) {
                    val a = quarters.getValue(from + 900)
                    val amounts = if (minutes == 15) a else {
                        val b = quarters.getValue(from + 1800)
                        DoubleArray(HD_POINTS) { a[it] + b[it] }
                    }
                    frames.add(AromeFrame(box, from, from + step, amounts))
                }
            } else {
                val amounts = hourly[end] ?: return emptyList()
                frames.add(AromeFrame(box, hour, end, amounts))
            }
            hour = end
        }
        return frames
    }
}

class AromeFrame(val box: AromeBox, val start: Long, val end: Long, private val values: DoubleArray) {
    val localMm get() = values[HD_POINTS / 2]

    // Conserver la maille locale courante si la voisine manque ou change de zone.
    fun interpolate(other: AromeFrame?, fraction: Double): AromeFrame {
        if (other == null || other.box != box) return this
        return AromeFrame(box, start, end, DoubleArray(HD_POINTS) { i ->
            values[i] + (other.values[i] - values[i]) * fraction
        })
    }

    // Le raccord progressif avec la prévision régionale conserve les valeurs
    // HD dans le disque central et reste ancré au sol pendant le zoom.
    fun applyTo(area: Area, totals: DoubleArray, known: DoubleArray, missing: DoubleArray) {
        val xs = DoubleArray(IMAGE_SIDE) { x ->
            area.lon((x + 0.5) * SIDE / IMAGE_SIDE - 0.5) * 100 - box.lon + COLS / 2
        }
        for (y in 0 until IMAGE_SIDE) {
            val row = box.lat - area.lat((y + 0.5) * SIDE / IMAGE_SIDE - 0.5) * 100 + ROWS / 2
            if (row <= 0 || row >= ROWS - 1) continue
            val v = row - row.toInt()
            for (x in xs.indices) {
                val col = xs[x]
                if (col <= 0 || col >= COLS - 1) continue
                val u = col - col.toInt()
                val j = row.toInt() * COLS + col.toInt()
                val top = values[j] * (1 - u) + values[j + 1] * u
                val bottom = values[j + COLS] * (1 - u) + values[j + COLS + 1] * u
                val mm = top * (1 - v) + bottom * v
                val distance = hypot((row - ROWS / 2) / (ROWS / 2), (col - COLS / 2) / (COLS / 2))
                val t = ((1 - distance) / 0.32).coerceIn(0.0, 1.0)
                val mix = t * t * (3 - 2 * t)
                val i = y * IMAGE_SIDE + x
                val weight = known[i] + missing[i]
                totals[i] = totals[i] * (1 - mix) + mm * weight * mix
                missing[i] *= 1 - mix
                known[i] = weight - missing[i]
            }
        }
    }
}
