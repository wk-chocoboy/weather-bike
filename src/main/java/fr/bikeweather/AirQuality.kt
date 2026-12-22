package fr.bikeweather

import androidx.annotation.StringRes
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

internal enum class Pollutant(@StringRes private val symbolRes: Int, @StringRes private val labelRes: Int, val field: String, val suffix: String) {
    FINE(R.string.weather_pm25_symbol, R.string.weather_pm25, "pm2_5", "pm2_5"),
    DUST(R.string.weather_pm10_symbol, R.string.weather_pm10, "pm10", "pm10"),
    NO2(R.string.weather_no2_symbol, R.string.weather_no2, "nitrogen_dioxide", "no2"),
    O3(R.string.weather_ozone_symbol, R.string.weather_ozone, "ozone", "o3"),
    SO2(R.string.weather_so2_symbol, R.string.weather_so2, "sulphur_dioxide", "so2");

    val symbol get() = labelText(symbolRes)
    val label get() = labelText(labelRes)


    val indexField get() = "european_aqi_$suffix"
}

internal data class Reading(val concentration: Double?, val index: Int?)
internal data class AirHour(val time: Long, val index: Int, val readings: Map<Pollutant, Reading>) {
    // Les concentrations brutes de polluants différents ne sont pas comparables.
    val dominant get() = readings.filterValues { it.index == index }.keys.joinToString(" · ") { it.symbol }
}

internal data class AirPeak(val hour: AirHour, val partial: Boolean)

internal data class AirForecast(val hours: Map<Long, AirHour>) {
    /** Le jour civil du départ peut durer 23 ou 25 heures. À égalité, garder le premier pic. */
    fun peak(date: LocalDate, zone: ZoneId): AirPeak? {
        val start = date.atStartOfDay(zone).toEpochSecond()
        val end = date.plusDays(1).atStartOfDay(zone).toEpochSecond()
        val day = hours.values.filter { it.time in start until end }.sortedBy { it.time }
        val peak = day.maxByOrNull { it.index } ?: return null
        return AirPeak(peak, day.size * 3600L < end - start)
    }

    fun covers(epoch: Long) = hours.containsKey(epoch / 3600 * 3600)
}

internal fun airUrl(place: Place): String {
    val fields = Pollutant.entries.joinToString(",") { "${it.field},${it.indexField}" }
    return "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${place.lat}&longitude=${place.lon}" +
        "&timezone=auto&timeformat=unixtime&forecast_days=4&hourly=european_aqi,$fields"
}

/** AQI européen horaire fourni par CAMS via Open-Meteo. Aucun remplissage des trous.
 * L’indice est associé à l’instant du départ, sans le décalage d’une heure des cumuls de pluie. */
internal fun parseAir(raw: String): AirForecast {
    val data = JSONObject(raw).getJSONObject("hourly")
    val times = data.getJSONArray("time")
    val hours = buildMap {
        for (i in 0 until times.length()) {
            val time = (times.opt(i) as? Number)?.toLong() ?: continue
            fun value(field: String) = (data.optJSONArray(field)?.opt(i) as? Number)?.toDouble()
                ?.takeIf { it.isFinite() && it >= 0 }
            val index = value("european_aqi")?.roundToInt() ?: continue
            val readings = Pollutant.entries.associateWith {
                Reading(value(it.field), value(it.indexField)?.roundToInt())
            }
            put(time, AirHour(time, index, readings))
        }
    }
    require(hours.isNotEmpty())
    return AirForecast(hours)
}

// Les bornes 20, 40, 60, 80 et 100 appartiennent à la tranche inférieure.
internal fun airLevel(index: Int) = when {
    index <= 20 -> 0
    index <= 40 -> 1
    index <= 60 -> 2
    index <= 80 -> 3
    index <= 100 -> 4
    else -> 5
}
