package fr.bikeweather

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

// Une tentative HTTP, y compris si le fournisseur répond par une erreur.
// Seuls des totaux entiers sont conservés. Une unité vaut dix dixièmes.
internal enum class ApiCall { FORECAST, AIR, CITY, TRIP_FORECAST, TRIP_AIR, ADDRESS, ROUTE, TILE }

internal fun weatherCost(url: String): Pair<ApiCall, Int> {
    if (url.startsWith("https://geocoding-api.")) return ApiCall.CITY to 10
    val air = url.startsWith("https://air-quality-api.")
    val query = url.substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
    fun count(name: String) = query[name]?.let { it.count { c -> c == ',' } + 1 } ?: 0
    val locations = count("latitude").coerceAtLeast(1)
    val kind = when {
        air && locations > 1 -> ApiCall.TRIP_AIR
        air -> ApiCall.AIR
        locations > 1 -> ApiCall.TRIP_FORECAST
        else -> ApiCall.FORECAST
    }
    // Requêtes de l'application limitées à un modèle et à moins de 14 jours.
    return kind to locations * (count("current") + count("hourly") + count("daily")).coerceAtLeast(10)
}

internal object ApiUsage {
    @Volatile private var prefs: SharedPreferences? = null
    fun init(context: Context) {
        prefs = context.getSharedPreferences("api_usage", Context.MODE_PRIVATE)
    }

    fun weather(url: String) {
        val (kind, tenths) = weatherCost(url)
        record(kind, tenths)
    }

    @Synchronized fun record(kind: ApiCall, tenths: Int = 0) {
        val store = prefs ?: return
        val day = LocalDate.now().toString()
        val edit = store.edit()
        for (period in listOf("day", "month")) {
            val date = if (period == "day") day else day.take(7)
            val rollover = store.getString(period, null) != date
            if (rollover) {
                edit.putString(period, date)
                ApiCall.entries.forEach { edit.remove(period + it.name) }
                edit.remove(period + "units")
            }
            fun add(key: String, delta: Int) {
                val prior = if (rollover) 0 else store.getInt(period + key, 0)
                edit.putInt(period + key, prior + delta)
            }
            add(kind.name, 1)
            if (tenths > 0) add("units", tenths)
        }
        edit.apply()
    }

    @Synchronized fun summary(month: Boolean): String {
        val period = if (month) "month" else "day"
        val date = LocalDate.now().toString().take(if (month) 7 else 10)
        val store = prefs?.takeIf { it.getString(period, null) == date }
        fun read(key: String) = store?.getInt(period + key, 0) ?: 0
        val counts = ApiCall.entries.map { read(it.name) }
        return labelText(R.string.api_totals, read("units") / 10.0, *counts.toTypedArray())
    }
}

internal fun countWeather(url: String) = ApiUsage.weather(url)
internal fun countTile(host: String) {
    if (host == "tile.openstreetmap.org") ApiUsage.record(ApiCall.TILE)
}
internal fun countAddress() = ApiUsage.record(ApiCall.ADDRESS)
internal fun countRoute() = ApiUsage.record(ApiCall.ROUTE)
