package fr.bikeweather

import android.app.Application
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.Instant
import kotlin.math.round

fun now() = Instant.now().epochSecond
fun networkError(error: Throwable) = when ((error as? Unavailable)?.status) {
    429 -> "Quota atteint. Réessaie plus tard."
    403 -> "Accès au service refusé."
    else -> "Données indisponibles. Vérifie la connexion."
}

class WeatherModel(app: Application, store: String) : AndroidViewModel(app) {
    constructor(app: Application) : this(app, "weather")
    private val prefs = app.getSharedPreferences(store, 0)
    var ride by mutableStateOf(Ride(prefs.getInt("speed", 20), Effort.entries[prefs.getInt("effort", 1)]))
        private set
    var place by mutableStateOf(prefs.getString("name", null)?.let {
        Place(it, prefs.getString("lat", null)!!.toDouble(), prefs.getString("lon", null)!!.toDouble())
    })
        private set
    var forecast by mutableStateOf<Forecast?>(null)
        private set
    var updated by mutableLongStateOf(0L)
        private set
    var message by mutableStateOf("")
    var loading by mutableStateOf(false)
        private set
    val rainGrids = mutableMapOf<Int, RainGrid>()
    private var request: Job? = null
    private var retryAt = 0L

    fun settings(value: Ride) {
        ride = value
        prefs.edit { putInt("speed", value.speed).putInt("effort", value.effort.ordinal) }
    }

    fun select(value: Place) {
        if (place != value) {
            rainGrids.clear()
            forecast = null
            updated = 0
            prefs.edit {
                putString("name", value.name).putString("lat", value.lat.toString())
                putString("lon", value.lon.toString()).remove("raw").remove("time")
            }
            place = value
        }
        load()
    }

    fun load(force: Boolean = false) {
        val target = place ?: return
        request?.cancel()
        request = viewModelScope.launch {
            loading = true
            message = ""
            val saved = prefs.getLong("time", 0)
            val age = now() - saved
            val raw = prefs.getString("raw", null)
            val cached = if (raw != null && age in 0..21600)
                withContext(Dispatchers.Default) { runCatching { parseForecast(raw, now()) }.getOrNull() }
            else null
            forecast = cached
            updated = saved
            if (cached == null || age >= 1800 || force) {
                try {
                    if (now() < retryAt) throw Unavailable(429)
                    val (text, result) = withContext(Dispatchers.IO) {
                        val response = fetch(forecastUrl(target))
                        response to parseForecast(response, now())
                    }
                    forecast = result
                    updated = now()
                    prefs.edit { putString("raw", text).putLong("time", updated) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (e is Unavailable && e.status == 429) retryAt = now() + 1800
                    message = networkError(e) + if (cached != null) " Prévisions en cache." else ""
                }
            }
            loading = false
        }
    }

    private val manager = app.getSystemService(LocationManager::class.java)
    private var timeout: Job? = null
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            stopLocation()
            select(Place("Ma position", round(location.latitude * 100) / 100, round(location.longitude * 100) / 100))
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Anciennes versions Android")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    fun stopLocation() {
        timeout?.cancel()
        manager?.removeUpdates(listener)
    }

    @Suppress("MissingPermission")
    fun locate() {
        stopLocation()
        val failure = "Position indisponible. Recherche une ville."
        try {
            if (manager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) != true) {
                message = failure
                return
            }
            message = "Recherche de ta position…"
            manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0L, 0f, listener)
            timeout = viewModelScope.launch {
                delay(12000)
                manager.removeUpdates(listener)
                message = failure
            }
        } catch (_: SecurityException) { message = failure }
    }
    override fun onCleared() = stopLocation()
}
