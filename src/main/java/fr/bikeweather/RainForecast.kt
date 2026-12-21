package fr.bikeweather

import org.json.JSONArray
import java.util.Locale
import kotlin.math.*

const val SIDE = 9
private const val POINTS = SIDE * SIDE
private const val QUARTER = 900L
val coverageSteps = listOf(4, 12, 36, 108)

// Échantillonnage uniforme dans la projection Web Mercator de la carte.
class Area(val place: Place, val stepKm: Int = coverageSteps.first()) {
    private val latRad = Math.toRadians(place.lat)
    private val centerY = asinh(tan(latRad))
    private val step = stepKm / (6378.137 * cos(latRad))
    fun lat(row: Double) = Math.toDegrees(atan(sinh(centerY - (row - SIDE / 2) * step)))
    fun lon(col: Double) = place.lon + Math.toDegrees((col - SIDE / 2) * step)

    // Garder le bord estompé en dehors de la fenêtre.
    fun covers(north: Double, east: Double, south: Double, west: Double) =
        north <= lat(0.0) && south >= lat(SIDE - 1.0) &&
            west >= lon(0.0) && east <= lon(SIDE - 1.0) && west <= east

    fun url(): String {
        require(abs(place.lat) < 85 && lon(-0.5) > -180 && lon(SIDE - 0.5) < 180)
        fun coords(value: (Int) -> Double) = (0 until POINTS).joinToString(",") {
            String.format(Locale.ROOT, "%.4f", value(it))
        }
        val lats = coords { lat((it / SIDE).toDouble()) }
        val lons = coords { lon((it % SIDE).toDouble()) }
        // Même famille de modèles à la périphérie de la fenêtre HD, avec
        // couverture nuageuse fournie par la grille courante AROME.
        val regional = if (lat(0.0) <= 55.4 && lat(8.0) >= 37.5 && lon(0.0) >= -12 && lon(8.0) <= 16)
            "&models=meteofrance_arome_seamless&cell_selection=nearest" else ""
        return "https://api.open-meteo.com/v1/forecast?latitude=$lats&longitude=$lons" +
            "&minutely_15=precipitation&past_minutely_15=6&forecast_minutely_15=101" +
            "&hourly=cloud_cover&forecast_hours=26&timeformat=unixtime&precipitation_unit=mm$regional"
    }
}

/**
 * Cumuls en mm entre [start] et [end], en secondes Unix. [clouds] exprime la nébulosité en %.
 * La valeur au repère provient en priorité de la maille HD, avant le lissage graphique.
 */
data class RainInterval(val start: Long, val end: Long, val amounts: List<Double?>,
                        val clouds: List<Double?> = emptyList(), val hd: AromeFrame? = null) {
    val localMm get() = hd?.localMm ?: amounts[POINTS / 2]
}

class RainGrid(val area: Area, val first: Long, private val points: List<List<Double?>>,
               private val clouds: List<List<Double?>>, private val offset: Int) {
    fun isCurrent(place: Place, now: Long) = place == area.place && now - first in 0 until QUARTER

    // À 10 h 15, le cumul fourni porte sur 10 h–10 h 15. Ne jamais additionner une case inconnue comme un zéro.
    fun intervals(minutes: Int, hd: List<AromeFrame> = emptyList()): List<RainInterval> {
        require(minutes in listOf(15, 30, 60))
        if (hd.isNotEmpty()) return hd.map { interval(it.start, it.end, it) }
        val step = minutes * 60L
        return List(1440 / minutes) { i -> interval(first + i * step, first + (i + 1) * step, null) }
    }

    // Un quart précédent et un suivant supplémentaire pour interpoler même
    // à la fin de la vue 1 h. Les données manquantes restent inconnues.
    fun nearRadar(hd: AromeForecast?): List<RainInterval> = (-1..5).map { i ->
        val start = first + i * QUARTER
        interval(start, start + QUARTER, hd?.quarter(start))
    }

    // À 14 h 37, le repère +24 h correspond au cumul de demain de 14 h à 15 h.
    // Les heures pleines préservent les cumuls HD, sans découpage artificiel.
    fun dayRadar(hd: AromeForecast?): List<RainInterval> = (-1..24).map { i ->
        val start = first / 3600 * 3600 + i * 3600L
        interval(start, start + 3600, hd?.hour(start))
    }

    private fun interval(from: Long, to: Long, hd: AromeFrame?): RainInterval {
        val start = offset + ((from - first) / QUARTER).toInt()
        val end = offset + ((to - first) / QUARTER).toInt()
        val totals = points.map { point ->
            val values = point.subList(start + 1, end + 1)
            if (values.any { it == null }) null else values.sumOf { it!! }
        }
        val hour = ((from + to) / 2 - first / 3600 * 3600) / 3600.0
        val h = floor(hour).toInt()
        val sky = clouds.map { values ->
            val a = values.getOrNull(h)
            val b = values.getOrNull(h + 1)
            if (a == null || b == null) null else a + (b - a) * (hour % 1)
        }
        return RainInterval(from, to, totals, sky, hd)
    }
}

/**
 * Vérifie l’ordre spatial et les horodatages avant d’associer les séries à la carte.
 * Les valeurs invalides restent inconnues pour que le rendu les distingue des zones sèches.
 */
fun parseGrid(raw: String, area: Area, now: Long): RainGrid {
    val rows = JSONArray(raw)
    require(rows.length() == POINTS)
    // À HH:45, les quatre cumuls de l’heure précédente se terminent aux
    // positions -6, -5, -4 et -3. À HH:00, la dernière heure se termine à +100.
    val stamps = rows.getJSONObject(0).getJSONObject("minutely_15").getJSONArray("time")
    val offset = 6
    require(stamps.length() == offset + 101)
    val first = stamps.getLong(offset)
    require(now - first in 0 until QUARTER)
    val clouds = mutableListOf<List<Double?>>()
    val points = List(POINTS) { id ->
        val row = rows.getJSONObject(id)
        require(row.optInt("location_id", 0) == id)
        require(row.getJSONObject("minutely_15_units").getString("precipitation") == "mm")
        val hourly = row.optJSONObject("hourly")
        val cloud = hourly?.optJSONArray("cloud_cover")
        val hours = hourly?.optJSONArray("time")
        clouds.add(List(26) { i ->
            if (hours?.optLong(i) != first / 3600 * 3600 + i * 3600L) null
            else (cloud?.opt(i) as? Number)?.toDouble()?.takeIf { it in 0.0..100.0 }
        })
        val data = row.getJSONObject("minutely_15")
        val times = data.getJSONArray("time")
        val mm = data.getJSONArray("precipitation")
        List(stamps.length()) { i ->
            require(times.getLong(i) == first + (i - offset) * QUARTER)
            (mm.opt(i) as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 }
        }
    }
    require(points.any { point -> point.drop(offset + 1).any { it != null } })
    return RainGrid(area, first, points, clouds, offset)
}
