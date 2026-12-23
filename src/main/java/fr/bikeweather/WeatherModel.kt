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
    429 -> labelText(R.string.error_quota)
    403 -> labelText(R.string.error_denied)
    else -> labelText(R.string.error_network)
}

/**
 * État partagé des quatre onglets. Le ViewModel survit à la rotation de l’écran.
 * [store] sépare les préférences de l’application de celles des tests Android.
 */
class WeatherModel(app: Application, store: String) : AndroidViewModel(app) {
    constructor(app: Application) : this(app, "weather")
    private val prefs = app.getSharedPreferences(store, 0)
    var ride by mutableStateOf(Ride(
        speed = prefs.getInt("speed", 20),
        effort = Effort.entries[prefs.getInt("effort", 1)],
        minutes = prefs.getInt("minutes", 30),
        sensitivity = Sensitivity.entries.firstOrNull { it.name == prefs.getString("sensitivity", null) }
            ?: Sensitivity.NORMAL
    ))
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
    internal var air by mutableStateOf<AirForecast?>(null)
        private set
    var airStatus by mutableStateOf("")
        private set
    private var airRequest: Job? = null
    private var airRetryAt = 0L
    internal val trip = TripModel(TripKey(app, store), viewModelScope)
    private var request: Job? = null
    private var retryAt = 0L

    // L’effort est déjà stocké par position. Préserver l’ordre des valeurs d’Effort
    // pour les mises à jour. La sensibilité est stockée par nom.
    fun settings(value: Ride) {
        ride = value
        prefs.edit {
            putInt("speed", value.speed)
            putInt("effort", value.effort.ordinal)
            putInt("minutes", value.minutes)
            putString("sensitivity", value.sensitivity.name)
        }
    }

    /**
     * Changer de lieu invalide la fiche avant de lancer le chargement pour éviter
     * d’afficher les conditions de la ville précédente sous le nouveau nom.
     */
    fun select(value: Place) {
        val previous = place
        if (previous != null && previous.lat == value.lat && previous.lon == value.lon) {
            if (previous.name != value.name) {
                place = value
                prefs.edit { putString("name", value.name) }
            }
            if (!loading) load()
            return
        }
        airRequest?.cancel()
        air = null
        airStatus = ""
        forecast = null
        updated = 0
        prefs.edit {
            putString("name", value.name).putString("lat", value.lat.toString())
            putString("lon", value.lon.toString()).remove("raw").remove("time")
                .remove("air").remove("airTime")
        }
        place = value
        load()
    }

    /**
     * Recalcule les heures disponibles à partir du JSON local avant tout appel réseau.
     * [force] permet de relire la météo après 2 min au lieu de 30 min. Le délai après HTTP 429 reste prioritaire.
     * Une fiche de moins de 6 h peut servir de secours si elle contient encore l’heure courante.
     */
    fun load(force: Boolean = false) {
        val target = place ?: return
        loadAir(target)
        request?.cancel()
        request = viewModelScope.launch {
            loading = true
            message = ""
            val saved = prefs.getLong("time", 0)
            val age = now() - saved
            val raw = prefs.getString("raw", null)
            val cached = if (raw != null && age in 0..21600)
                withContext(Dispatchers.Default) { runCatching { parseForecast(raw, now(), DepartureRules.coverage) }.getOrNull() }
            else null
            forecast = cached
            updated = saved
            if (cached == null || cached.days.isEmpty() || needsWeather(age, force)) {
                try {
                    if (now() < retryAt) throw Unavailable(429)
                    val (text, result) = withContext(Dispatchers.IO) {
                        val response = fetch(forecastUrl(target))
                        response to parseForecast(response, now(), DepartureRules.coverage)
                    }
                    forecast = result
                    updated = now()
                    prefs.edit { putString("raw", text).putLong("time", updated) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (e is Unavailable && e.status == 429) retryAt = now() + 1800
                    message = if (cached != null) labelText(R.string.error_cached, networkError(e)) else networkError(e)
                }
            }
            loading = false
        }
    }

    // L’air a son propre cache et son propre quota. Une panne ne bloque jamais la météo.
    private fun loadAir(target: Place) {
        if (airRequest?.isActive == true) return
        airRequest = viewModelScope.launch {
            val saved = prefs.getLong("airTime", 0)
            val age = now() - saved
            val raw = prefs.getString("air", null)
            val cached = if (raw != null && age in 0..21600) withContext(Dispatchers.Default) {
                runCatching { parseAir(raw) }.getOrNull()
            } else null
            air = cached
            airStatus = ""
            if (age < 3600 && cached?.covers(now()) == true) return@launch
            airStatus = labelText(R.string.weather_air_refresh)
            try {
                if (now() < airRetryAt) throw Unavailable(429)
                val (text, result) = withContext(Dispatchers.IO) {
                    val response = fetch(airUrl(target))
                    response to parseAir(response)
                }
                air = result
                airStatus = ""
                prefs.edit { putString("air", text).putLong("airTime", now()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is Unavailable && e.status == 429) airRetryAt = now() + 1800
                airStatus = if (cached != null) labelText(R.string.error_air_cache)
                    else labelText(R.string.error_air, networkError(e))
            }
        }
    }

    private val manager = app.getSystemService(LocationManager::class.java)
    private var timeout: Job? = null
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            stopLocation()
            select(Place(labelText(R.string.location_current), round(location.latitude * 100) / 100, round(location.longitude * 100) / 100))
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

    /**
     * Demande ponctuelle après accord de localisation approximative dans l’interface.
     * Arrêt à la première position ou après 12 s. Les coordonnées sont arrondies avant [select].
     */
    @Suppress("MissingPermission")
    fun locate() {
        stopLocation()
        val failure = labelText(R.string.error_location)
        try {
            if (manager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) != true) {
                message = failure
                return
            }
            message = labelText(R.string.location_search)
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
