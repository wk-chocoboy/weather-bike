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
        return "https://api.open-meteo.com/v1/forecast?latitude=$lats&longitude=$lons" +
            "&minutely_15=precipitation&forecast_minutely_15=97" +
            "&hourly=cloud_cover&forecast_hours=26&timeformat=unixtime&precipitation_unit=mm"
    }
}

data class RainInterval(val start: Long, val end: Long, val amounts: List<Double?>,
                        val clouds: List<Double?> = emptyList()) {
    val localMm get() = amounts[POINTS / 2]
}

class RainGrid(val area: Area, val first: Long, private val points: List<List<Double?>>,
               private val clouds: List<List<Double?>>) {
    fun isCurrent(place: Place, now: Long) = place == area.place && now - first in 0 until QUARTER

    // À 10 h 15, le cumul fourni porte sur 10 h–10 h 15. Ne jamais additionner une case inconnue comme un zéro.
    fun intervals(minutes: Int): List<RainInterval> {
        require(minutes in listOf(15, 30, 60))
        val count = minutes / 15
        return List(96 / count) { i ->
            val start = i * count
            val totals = points.map { point ->
                val values = point.subList(start + 1, start + count + 1)
                if (values.any { it == null }) null else values.sumOf { it!! }
            }
            val from = first + start * QUARTER
            val to = from + count * QUARTER
            // Couverture au milieu du créneau entre deux prévisions horaires UTC.
            val hour = (first % 3600 + start * QUARTER + (to - from) / 2) / 3600.0
            val h = hour.toInt()
            val sky = clouds.map { values ->
                val a = values[h]
                val b = values[h + 1]
                if (a == null || b == null) null else a + (b - a) * (hour % 1)
            }
            RainInterval(from, to, totals, sky)
        }
    }
}

fun parseGrid(raw: String, area: Area, now: Long): RainGrid {
    val rows = JSONArray(raw)
    require(rows.length() == POINTS)
    val first = rows.getJSONObject(0).getJSONObject("minutely_15").getJSONArray("time").getLong(0)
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
        List(97) { i ->
            require(times.getLong(i) == first + i * QUARTER)
            (mm.opt(i) as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 }
        }
    }
    require(points.any { point -> point.drop(1).any { it != null } })
    return RainGrid(area, first, points, clouds)
}
