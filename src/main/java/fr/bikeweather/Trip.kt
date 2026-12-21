package fr.bikeweather

import okhttp3.HttpUrl.Companion.toHttpUrl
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
                middle = Place("Mi-parcours", a.lat + (b.lat - a.lat) * fraction,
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

// Un client dédié, sans redirection. La clé reste dans l’en-tête HTTPS du seul hôte HeiGIT.
internal object Ors {
    private const val host = "https://api.heigit.org"
    private val http = OkHttpClient.Builder().followRedirects(false)
        .callTimeout(22, TimeUnit.SECONDS).build()

    private fun call(key: String, request: Request.Builder): String {
        val message = request.header("Authorization", key)
            .header("User-Agent", "BikeWeather/0.1.11 (Android fr.bikeweather)").build()
        return http.newCall(message).execute().use {
            if (!it.isSuccessful) throw Unavailable(it.code)
            it.body?.string() ?: throw IOException()
        }
    }

    fun search(key: String, text: String): List<Place> {
        val url = "$host/pelias/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("text", text.trim()).addQueryParameter("size", "6").build()
        return addresses(call(key, Request.Builder().url(url)))
    }

    fun route(key: String, from: Place, to: Place): CycleRoute {
        val coordinates = JSONArray()
        for (p in listOf(from, to)) coordinates.put(JSONArray().put(p.lon).put(p.lat))
        val data = JSONObject().put("coordinates", coordinates).put("instructions", false)
            .put("units", "m").toString().toRequestBody("application/json".toMediaType())
        return parseRoute(call(key, Request.Builder()
            .url("$host/openrouteservice/v2/directions/cycling-regular/geojson").post(data)))
    }
}

/** Une requête groupée. Arrondi à environ 100 m pour la météo seulement.
 * La marge couvre le dernier départ à 10 km/h, l’heure entamée et le cumul suivant.
 */
internal fun routeWeather(route: CycleRoute): List<Forecast?> {
    val count = (27 + ceil(route.metres / 10000).toInt()).coerceAtMost(168)
    fun coords(f: (Place) -> Double) = route.points.joinToString(",") { (round(f(it) * 1000) / 1000).toString() }
    val raw = fetch("https://api.open-meteo.com/v1/forecast?latitude=${coords { it.lat }}" +
        "&longitude=${coords { it.lon }}&timezone=auto&timeformat=unixtime&wind_speed_unit=kmh" +
        "&hourly=$fields,precipitation_probability&forecast_hours=$count&past_hours=1")
    return parseTripWeather(raw, now(), count)
}

internal fun parseTripWeather(raw: String, now: Long, count: Int): List<Forecast?> {
    val results = JSONArray(raw)
    require(results.length() == 3)
    return List(3) { i ->
        runCatching { parseForecast(results.getJSONObject(i).toString(), now, count) }.getOrNull()
    }.also { if (it.first() == null) throw IOException("Prévisions de départ absentes") }
}

internal data class Passage(val instant: Long, val hour: Hour?)
internal data class TripPlan(val ride: Ride, val stops: List<Passage>, val advice: Advice?)

/** Recherche par instant réel dans chaque série locale, y compris au changement d’heure.
 * La durée du trajet remplace la durée manuelle seulement pour cet onglet.
 */
internal fun planTrip(route: CycleRoute, forecasts: List<Forecast?>, departure: Long, profile: Ride): TripPlan {
    val ride = profile.copy(minutes = rideMinutes(route.metres, profile.speed))
    val stops = forecasts.mapIndexed { i, forecast ->
        val at = departure + (ride.minutes * i / 2.0).roundToLong() * 60
        Passage(at, forecast?.hours?.find { at - it.time in 0..3599 })
    }
    val advice = stops.first().hour?.let { h ->
        recommend(h, ride, stops.drop(1).mapNotNull { it.hour }, stops.any { it.hour == null })
    }
    return TripPlan(ride, stops, advice)
}
