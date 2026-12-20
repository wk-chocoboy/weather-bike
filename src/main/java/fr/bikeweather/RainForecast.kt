package fr.bikeweather

import org.json.JSONArray
import java.util.Locale
import kotlin.math.*

const val SIDE = 9
private const val POINTS = SIDE * SIDE
private const val QUARTER = 900L
private const val LAT_STEP = 4.0 / 111.32

// Chaque case de 4 km représente une prévision ponctuelle en son centre.
class Area(val place: Place) {
    private val lonStep = LAT_STEP / cos(Math.toRadians(place.lat))
    fun lat(row: Double) = place.lat - (row - SIDE / 2) * LAT_STEP
    fun lon(col: Double) = place.lon + (col - SIDE / 2) * lonStep

    fun url(): String {
        require(abs(place.lat) < 85 && abs(place.lon) + lonStep * SIDE / 2 < 180)
        fun coords(value: (Int) -> Double) = (0 until POINTS).joinToString(",") {
            String.format(Locale.ROOT, "%.4f", value(it))
        }
        val lats = coords { lat((it / SIDE).toDouble()) }
        val lons = coords { lon((it % SIDE).toDouble()) }
        return "https://api.open-meteo.com/v1/forecast?latitude=$lats&longitude=$lons" +
            "&minutely_15=precipitation&forecast_minutely_15=97&timeformat=unixtime&precipitation_unit=mm"
    }
}

data class RainInterval(val start: Long, val end: Long, val amounts: List<Double?>) {
    val localMm get() = amounts[POINTS / 2]
}

class RainGrid(val area: Area, val first: Long, private val points: List<List<Double?>>) {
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
            RainInterval(first + start * QUARTER, first + (start + count) * QUARTER, totals)
        }
    }
}

fun parseGrid(raw: String, area: Area, now: Long): RainGrid {
    val rows = JSONArray(raw)
    require(rows.length() == POINTS)
    val first = rows.getJSONObject(0).getJSONObject("minutely_15").getJSONArray("time").getLong(0)
    require(now - first in 0 until QUARTER)
    val points = List(POINTS) { id ->
        val row = rows.getJSONObject(id)
        require(row.optInt("location_id", 0) == id)
        require(row.getJSONObject("minutely_15_units").getString("precipitation") == "mm")
        val data = row.getJSONObject("minutely_15")
        val times = data.getJSONArray("time")
        val mm = data.getJSONArray("precipitation")
        List(97) { i ->
            require(times.getLong(i) == first + i * QUARTER)
            (mm.opt(i) as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0 }
        }
    }
    require(points.any { point -> point.drop(1).any { it != null } })
    return RainGrid(area, first, points)
}

// Intensité moyenne en mm/h, pour garder la même échelle quand le pas change.
fun rainColor(mm: Double?, minutes: Int): String = when {
    mm == null -> "#848590"
    mm <= 0 -> "#ffffff"
    mm * 60 / minutes < 1 -> "#7bcdf9"
    mm * 60 / minutes < 3 -> "#3387ed"
    mm * 60 / minutes < 8 -> "#424cc8"
    else -> "#8b258c"
}
