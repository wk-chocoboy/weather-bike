package fr.bikeweather

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.*

/** Les coordonnées GeoJSON sont toujours dans l’ordre longitude, latitude. */
private fun JSONArray.point(name: String = "") = Place(name, getDouble(1), getDouble(0)).also {
    require(it.lat in -90.0..90.0 && it.lon in -180.0..180.0)
}

internal fun addresses(raw: String): List<Place> {
    val features = JSONObject(raw).getJSONArray("features")
    return (0 until features.length()).mapNotNull { i ->
        val item = features.optJSONObject(i) ?: return@mapNotNull null
        val label = item.optJSONObject("properties")?.optString("label") ?: return@mapNotNull null
        if (label.isBlank()) return@mapNotNull null
        runCatching { item.getJSONObject("geometry").getJSONArray("coordinates").point(label) }.getOrNull()
    }.distinct()
}

internal fun rideMinutes(metres: Double, speed: Int) = ceil(metres * 60 / (1000 * speed)).toInt()

private fun distance(a: Place, b: Place): Double {
    val x = sin(Math.toRadians(b.lat - a.lat) / 2)
    val y = sin(Math.toRadians(b.lon - a.lon) / 2)
    val h = x*x + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * y*y
    return 12742000 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

/** Interpole à la moitié de la longueur parcourue, même si les sommets sont irréguliers. */
internal class CycleRoute(val metres: Double, val line: List<Place>) {
    val points: List<Place>
    init {
        require(metres.isFinite() && metres > 0 && line.size >= 2)
        val lengths = line.zipWithNext(::distance)
        var remaining = lengths.sum() / 2
        require(remaining > 0)
        var middle = line.last()
        for ((i, length) in lengths.withIndex()) {
            if (length > 0 && remaining <= length) {
                val a = line[i]
                val b = line[i+1]
                val fraction = remaining / length
                val delta = (b.lon - a.lon + 540) % 360 - 180
                middle = Place(labelText(R.string.common_middle), a.lat + (b.lat - a.lat) * fraction,
                    (a.lon + delta * fraction + 540) % 360 - 180)
                break
            }
            remaining -= length
        }
        points = listOf(line.first(), middle, line.last())
    }
}

internal fun parseRoute(raw: String): CycleRoute {
    val feature = JSONObject(raw).getJSONArray("features").getJSONObject(0)
    val geometry = feature.getJSONObject("geometry")
    require(geometry.getString("type") == "LineString")
    val coords = geometry.getJSONArray("coordinates")
    val metres = feature.getJSONObject("properties").getJSONObject("summary").getDouble("distance")
    return CycleRoute(metres, List(coords.length()) { coords.getJSONArray(it).point() })
}

// Jeton App Check limité au relais de la variante, sans redirection.
internal object TripRelay {
    private val host = relayHost
    private val http = OkHttpClient.Builder().followRedirects(false).retryOnConnectionFailure(false)
        .callTimeout(22, TimeUnit.SECONDS).build()

    fun valid(token: String) = token.length in 32..8192 && token.all { it.code in 33..126 }

    internal fun post(token: String, path: String, data: JSONObject): Request {
        require(valid(token))
        return Request.Builder().url("$host/$path")
            .header("X-Firebase-AppCheck", token)
            .post(data.toString().toRequestBody("application/json".toMediaType())).build()
    }

    internal suspend fun call(request: Request): String {
        val limit = if (request.url.encodedPath.endsWith("/route")) 4L * 1024 * 1024 else 128L * 1024
        return http.newCall(request).readJson(limit)
    }

    // Appelé sur Dispatchers.IO. Le SDK réutilise le jeton valide.
    private suspend fun token(refresh: Boolean): String = kotlinx.coroutines.runInterruptible {
        try {
            val task = com.google.firebase.appcheck.FirebaseAppCheck.getInstance().getAppCheckToken(refresh)
            com.google.android.gms.tasks.Tasks.await(task, 15, TimeUnit.SECONDS).token
        } catch (_: java.util.concurrent.ExecutionException) {
            throw Unavailable(401)
        }
    }

    internal suspend fun <T> authorized(block: suspend (String) -> T): T {
        val cached = token(false)
        return try { block(cached) } catch (e: Unavailable) {
            if (e.status != 401) throw e
            block(token(true))
        }
    }

    suspend fun search(text: String) = authorized { search(it, text) }
    suspend fun route(from: Place, to: Place) = authorized { route(it, from, to) }

    internal fun addressRequest(token: String, text: String): Request {
        require(text.trim().length in 3..160)
        return post(token, "search", JSONObject().put("text", text.trim()))
    }

    internal fun routeRequest(token: String, from: Place, to: Place): Request {
        val coordinates = JSONArray()
        for (p in listOf(from, to)) coordinates.put(JSONArray().put(p.lon).put(p.lat))
        return post(token, "route", JSONObject().put("coordinates", coordinates))
    }

    suspend fun search(token: String, text: String) =
        addresses(call(addressRequest(token, text).also { countAddress() }))

    suspend fun route(token: String, from: Place, to: Place) =
        parseRoute(call(routeRequest(token, from, to).also { countRoute() }))
}

// Même arrondi (~100 m) et même ordre des trois points pour les deux services.
// Prévoir aussi le dernier départ à 10 km/h et le cumul de l’heure suivante.
private val CycleRoute.horizon get() = (weekCoverage + ceil(metres / 10000).toInt()).coerceAtMost(384)
private fun CycleRoute.query(count: Int): String {
    fun coords(f: (Place) -> Double) = points.joinToString(",") { (round(f(it) * 1000) / 1000).toString() }
    return "latitude=${coords { it.lat }}&longitude=${coords { it.lon }}" +
        "&timeformat=unixtime&forecast_hours=$count&past_hours=1"
}

internal fun routeAirUrl(route: CycleRoute) =
    "https://air-quality-api.open-meteo.com/v1/air-quality?${route.query(96)}&hourly=european_aqi"

internal suspend fun routeAir(route: CycleRoute): List<AirForecast?> {
    val raw = fetch(routeAirUrl(route))
    return parseTripAir(raw)
}

internal fun parseTripAir(raw: String): List<AirForecast?> {
    val results = JSONArray(raw)
    require(results.length() == 3)
    return List(3) { i -> runCatching { parseAir(results.getJSONObject(i).toString()) }.getOrNull() }
}

internal fun routeWeatherUrl(route: CycleRoute) =
    "https://api.open-meteo.com/v1/forecast?${route.query(route.horizon)}&timezone=auto&wind_speed_unit=kmh" +
        "&hourly=$fields,precipitation_probability"

internal suspend fun routeWeather(route: CycleRoute, clock: () -> Long = ::now): List<Forecast?> {
    val count = route.horizon
    val raw = fetch(routeWeatherUrl(route))
    return parseTripWeather(raw, clock(), count)
}

internal fun parseTripWeather(raw: String, now: Long, count: Int): List<Forecast?> {
    val results = JSONArray(raw)
    require(results.length() == 3)
    return List(3) { i ->
        runCatching { parseForecast(results.getJSONObject(i).toString(), now, count) }.getOrNull()
    }.also { if (it.first() == null) throw IOException(labelText(R.string.error_start_forecast)) }
}

internal data class Passage(val instant: Long, val hour: Hour?, val aqi: Int? = null)
internal data class TripPlan(val ride: Ride, val stops: List<Passage>, val advice: Advice?) {
    // Ces maxima peuvent provenir de points différents. Ne pas additionner les risques.
    val rain = stops.mapNotNull { it.hour?.risk }.maxOrNull()
    val wind = stops.mapNotNull { it.hour?.wind }.maxOrNull()
    val gust = stops.mapNotNull { it.hour?.gust }.maxOrNull()
    val aqi = stops.mapNotNull { it.aqi }.maxOrNull()
    val partial = stops.any { it.hour?.risk == null || it.hour.wind == null || it.hour.gust == null || it.aqi == null }
}

/** Recherche par instant réel dans chaque série locale, y compris au changement d’heure.
 * La durée du trajet remplace la durée manuelle seulement pour cet onglet.
 */
internal fun planTrip(route: CycleRoute, forecasts: List<Forecast?>, departure: Long, profile: Ride,
                     air: List<AirForecast?> = emptyList()): TripPlan {
    val ride = profile.copy(minutes = rideMinutes(route.metres, profile.speed))
    val stops = forecasts.mapIndexed { i, forecast ->
        val at = departure + (ride.minutes * i / 2.0).roundToLong() * 60
        val index = air.getOrNull(i)?.hours?.get(at / 3600 * 3600)?.index
        Passage(at, forecast?.hours?.find { at - it.time in 0..3599 }, index)
    }
    val advice = stops.first().hour?.let { h ->
        recommend(h, ride, stops.drop(1).mapNotNull { it.hour }, stops.any { it.hour == null })
    }
    return TripPlan(ride, stops, advice)
}
