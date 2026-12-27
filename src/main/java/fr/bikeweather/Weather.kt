package fr.bikeweather

import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class Place(val name: String, val lat: Double, val lon: Double)
/** Créneaux ordonnés par instant UTC. [zone] sert à afficher l’heure locale du départ. */
data class Forecast(val zone: ZoneId, val hours: List<Hour>, val days: List<Day> = emptyList())

/** Synthèse fournie pour un jour civil du lieu. Le risque est le maximum horaire. */
data class Day(
    val date: LocalDate, val code: Int?, val low: Int?, val high: Int?,
    val risk: Int?, val mm: Double?, val wind: Int?, val gust: Int?
)

class Unavailable(val status: Int) : IOException()

private val weatherHttp by lazy {
    OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(22, TimeUnit.SECONDS).followRedirects(false).retryOnConnectionFailure(false).build()
}

suspend fun fetch(url: String): String {
    val request = Request.Builder().url(url).header("User-Agent", "BikeWeather/0.1 (Android fr.bikeweather)").build()
    require(request.isHttps)
    countWeather(url)
    val limit = if (request.url.host == "geocoding-api.open-meteo.com") 128L * 1024 else 1024L * 1024
    return weatherHttp.newCall(request).readJson(limit)
}

suspend fun cities(query: String): List<Place> {
    val name = URLEncoder.encode(query.trim(), "UTF-8")
    val data = JSONObject(fetch("https://geocoding-api.open-meteo.com/v1/search?name=$name&language=${uiLocale.language}&count=8"))
    val results = data.optJSONArray("results") ?: return emptyList()
    return List(results.length()) {
        val city = results.getJSONObject(it)
        val label = listOf("name", "admin1", "country").map { key -> city.optString(key) }
            .filter { s -> s.isNotBlank() }.distinct().joinToString(", ")
        Place(label, city.getDouble("latitude"), city.getDouble("longitude"))
    }
}

internal const val fields = "temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m," +
    "wind_direction_10m,wind_gusts_10m,precipitation,weather_code,is_day,cloud_cover"

/**
 * Les heures supplémentaires couvrent les bords de la fenêtre glissante.
 * Le dernier départ affiché a encore besoin des cumuls fournis à l’heure suivante.
 */
internal const val weekCoverage = 7 * 24 + 3

fun forecastUrl(place: Place) = "https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}" +
    "&timezone=auto&timeformat=unixtime&wind_speed_unit=kmh&temperature_unit=celsius&precipitation_unit=mm" +
    "&current=${fields.replace("wind_gusts_10m,", "")}&hourly=$fields,precipitation_probability&forecast_hours=${weekCoverage + 1}&past_hours=1" +
    "&forecast_days=7&daily=weather_code,temperature_2m_min,temperature_2m_max," +
    "precipitation_probability_max,precipitation_sum,wind_speed_10m_max,wind_gusts_10m_max"

private fun Any?.number() = (this as? Number)?.toDouble()?.takeIf { it.isFinite() }

/**
 * Construit jusqu’à [limit] départs (24 par défaut) à partir de [now] en secondes Unix.
 * Seul le premier peut utiliser les conditions actuelles de 30 min au plus.
 * Un champ absent reste inconnu. Une rupture horaire dans la série de départs est rejetée.
 */
fun parseForecast(raw: String, now: Long, limit: Int = 24): Forecast {
    val json = JSONObject(raw)
    val zone = ZoneId.of(json.getString("timezone"))
    val data = json.getJSONObject("hourly")
    val stamps = data.getJSONArray("time")
    val current = json.optJSONObject("current")?.takeIf { now - it.optLong("time") in 0..1800 }
    val start = (0 until stamps.length()).lastOrNull { now - stamps.getLong(it) in 0..3599 }
        ?: throw IOException(labelText(R.string.error_expired))
    fun hourly(key: String, index: Int) = data.optJSONArray(key)?.opt(index).number()
    val hours = (start until minOf(start + limit, stamps.length())).map { i ->
        val time = stamps.getLong(i)
        require(time == stamps.getLong(start) + (i-start)*3600L)
        val actual = current.takeIf { i == start }
        fun field(key: String) = actual?.opt(key).number() ?: hourly(key, i)
        // Les cumuls, probabilités et maxima horaires décrivent l'intervalle qui se termine à l'heure indiquée.
        val next = i + 1
        val valid = stamps.optLong(next) == time + 3600
        fun after(key: String) = if (valid) hourly(key, next) else null
        Hour(time, field("temperature_2m"), field("apparent_temperature"),
            field("relative_humidity_2m")?.toInt(), field("wind_speed_10m")?.toInt(),
            field("wind_direction_10m")?.toInt(), after("wind_gusts_10m")?.toInt(),
            after("precipitation_probability")?.toInt()?.takeIf { it in 0..100 },
            after("precipitation"), (actual?.opt("weather_code").number() ?: after("weather_code"))?.toInt(),
            (actual?.opt("precipitation").number() ?: 0.0) > 0, field("is_day")?.let { it == 1.0 },
            field("cloud_cover")?.toInt()?.takeIf { it in 0..100 }, intervalCode = after("weather_code")?.toInt())
    }
    require(hours.any { it.temp != null })
    val today = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
    return Forecast(zone, hours, parseDays(json.optJSONObject("daily"), zone, today))
}

/**
 * Les résumés sont indépendants des 24 départs. Un ancien cache reste utilisable.
 * On vise le milieu du jour pour absorber un décalage d’une heure autour du passage
 * à l’heure d’été ou d’hiver si le fournisseur conserve un décalage UTC fixe.
 */
internal fun parseDays(data: JSONObject?, zone: ZoneId, today: LocalDate): List<Day> {
    val stamps = data?.optJSONArray("time") ?: return emptyList()
    val from = today.atStartOfDay(zone).toEpochSecond()
    val end = today.plusDays(7).atStartOfDay(zone).toEpochSecond()
    return (0 until stamps.length()).mapNotNull { i ->
        val noon = stamps.opt(i).number()?.toLong()?.plus(12 * 3600) ?: return@mapNotNull null
        if (noon !in from until end) return@mapNotNull null
        val date = Instant.ofEpochSecond(noon).atZone(zone).toLocalDate()
        fun value(key: String) = data.optJSONArray(key)?.opt(i).number()
        fun speed(key: String) = value(key)?.takeIf { it >= 0 }?.roundToInt()
        Day(date, value("weather_code")?.toInt(),
            value("temperature_2m_min")?.roundToInt(), value("temperature_2m_max")?.roundToInt(),
            value("precipitation_probability_max")?.takeIf { it in 0.0..100.0 }?.roundToInt(),
            value("precipitation_sum")?.takeIf { it >= 0 },
            speed("wind_speed_10m_max"), speed("wind_gusts_10m_max"))
    }.distinctBy { it.date }.sortedBy { it.date }
}

internal fun needsWeather(age: Long, manual: Boolean) =
    age < 0 || age >= (if (manual) 120L else 1800L)

// Les bornes locales incluent les journées de 23 et 25 heures.
internal fun Forecast.daySlots(epochDay: Long): IntRange? {
    val day = LocalDate.ofEpochDay(epochDay)
    val start = day.atStartOfDay(zone).toEpochSecond()
    val end = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
    val first = hours.indexOfFirst { it.time in start until end }
    if (first < 0) return null
    return first..hours.indexOfLast { it.time < end }
}

internal fun List<Hour>.onLocalDay(departure: Long, zone: ZoneId): List<Hour> {
    val day = Instant.ofEpochSecond(departure).atZone(zone).toLocalDate()
    val start = day.atStartOfDay(zone).toEpochSecond()
    val end = day.plusDays(1).atStartOfDay(zone).toEpochSecond()
    return filter { it.time in start until end }
}
