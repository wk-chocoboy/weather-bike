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

// Les anciennes versions enregistrent l’effort par position et la sensibilité par nom.
internal fun restoredRide(values: Map<String, *>): Ride {
    val defaults = Ride()
    return Ride(
        speed = (values["speed"] as? Int)?.takeIf { it in 10..35 } ?: defaults.speed,
        effort = (values["effort"] as? Int)?.let { Effort.entries.getOrNull(it) } ?: defaults.effort,
        minutes = (values["minutes"] as? Int)?.takeIf { it in 15..180 && it % 15 == 0 } ?: defaults.minutes,
        sensitivity = Sensitivity.entries.firstOrNull { it.name == values["sensitivity"] } ?: defaults.sensitivity
    )
}

internal fun restoredPlace(values: Map<String, *>): Place? {
    val name = (values["name"] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val lat = (values["lat"] as? String)?.toDoubleOrNull() ?: return null
    val lon = (values["lon"] as? String)?.toDoubleOrNull() ?: return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    return Place(name, lat, lon)
}

/**
 * État partagé des trois onglets. Le ViewModel survit à la rotation de l’écran.
 * [store] sépare les préférences de l’application de celles des tests Android.
 */
class WeatherModel(
    app: Application, store: String,
    private val clock: () -> Long = ::now,
    private val download: suspend (String) -> String = ::fetch
) : AndroidViewModel(app) {
    constructor(app: Application) : this(app, "weather")
    private val prefs = app.getSharedPreferences(store, 0)
    var followDevice by mutableStateOf(prefs.all["followDevice"] as? Boolean
        ?: (prefs.contains("locatedAt") || isLegacyPosition(prefs.all)))
        private set
    var locating by mutableStateOf(false)
        private set

    init {
        if (followDevice) prefs.edit { putBoolean("followDevice", true) }
        val values = prefs.all
        val stamp = clock()
        if (expiredLocation(values, stamp) || restoredPlace(values) == null) prefs.removeLocation()
        else {
            if ("locatedAt" !in values && isLegacyPosition(values))
                (values["time"] as? Long)?.let { time -> prefs.edit { putLong("locatedAt", time) } }
            prefs.pruneForecasts(stamp)
        }
    }
    var ride by mutableStateOf(restoredRide(prefs.all))
        private set
    var place by mutableStateOf(restoredPlace(prefs.all))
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
    internal val trip = TripModel(viewModelScope, clock)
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

    fun forgetLocation() {
        stopLocation()
        request?.cancel()
        airRequest?.cancel()
        trip.forget()
        followDevice = false
        prefs.edit { remove("followDevice") }
        prefs.removeLocation()
        forecast = null
        updated = 0
        air = null
        airStatus = ""
        loading = false
        message = ""
        place = null
    }

    fun select(value: Place, located: Boolean = false) {
        followDevice = located
        val previous = place
        val same = previous != null && previous.lat == value.lat && previous.lon == value.lon
        prefs.edit {
            if (located) putBoolean("followDevice", true) else remove("followDevice")
            putString("name", value.name).putString("lat", value.lat.toString()).putString("lon", value.lon.toString())
            if (located) putLong("locatedAt", clock()) else remove("locatedAt")
            if (!same) remove("raw").remove("time").remove("air").remove("airTime")
        }
        place = value
        if (same) {
            if (!loading) load()
            return
        }
        trip.begin(value)
        airRequest?.cancel()
        air = null
        airStatus = ""
        forecast = null
        updated = 0
        load()
    }

    /**
     * Recalcule les heures disponibles à partir du JSON local avant tout appel réseau.
     * [force] permet de relire la météo après 2 min au lieu de 30 min. Le délai après HTTP 429 reste prioritaire.
     * Une fiche de moins de 6 h peut servir de secours si elle contient encore l’heure courante.
     */
    fun load(force: Boolean = false) {
        val target = place ?: return
        // L’expiration sur disque ne doit pas effacer un trajet en cours.
        if (expiredLocation(prefs.all, clock())) prefs.removeLocation()
        prefs.pruneForecasts(clock())
        loadAir(target)
        request?.cancel()
        request = viewModelScope.launch {
            loading = true
            message = ""
            val cache = prefs.all
            val saved = cache["time"] as? Long ?: 0L
            val age = clock() - saved
            val raw = cache["raw"] as? String
            val cached = if (raw != null && age in 0..21600)
                withContext(Dispatchers.Default) { runCatching { parseForecast(raw, clock(), weekCoverage) }.getOrNull() }
            else null
            forecast = cached
            updated = saved
            if (cached == null || cached.days.isEmpty() || needsWeather(age, force)) {
                try {
                    if (clock() < retryAt) throw Unavailable(429)
                    val (text, result) = withContext(Dispatchers.IO) {
                        val response = download(forecastUrl(target))
                        response to parseForecast(response, clock(), weekCoverage)
                    }
                    forecast = result
                    updated = clock()
                    if (prefs.contains("name")) prefs.edit { putString("raw", text).putLong("time", updated) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ensureActive()
                    if (e is Unavailable && e.status == 429) retryAt = clock() + 1800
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
            val cache = prefs.all
            val saved = cache["airTime"] as? Long ?: 0L
            val age = clock() - saved
            val raw = cache["air"] as? String
            val cached = if (raw != null && age in 0..21600) withContext(Dispatchers.Default) {
                runCatching { parseAir(raw) }.getOrNull()
            } else null
            air = cached
            airStatus = ""
            if (age < 3600 && cached?.covers(clock()) == true) return@launch
            airStatus = labelText(R.string.weather_air_refresh)
            try {
                if (clock() < airRetryAt) throw Unavailable(429)
                val (text, result) = withContext(Dispatchers.IO) {
                    val response = download(airUrl(target))
                    response to parseAir(response)
                }
                air = result
                airStatus = ""
                if (prefs.contains("name")) prefs.edit { putString("air", text).putLong("airTime", clock()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                if (e is Unavailable && e.status == 429) airRetryAt = clock() + 1800
                airStatus = if (cached != null) labelText(R.string.error_air_cache)
                    else labelText(R.string.error_air, networkError(e))
            }
        }
    }

    private val manager = app.getSystemService(LocationManager::class.java)
    private var timeout: Job? = null
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (timeout?.isActive != true) return
            stopLocation()
            select(Place(labelText(R.string.location_current), round(location.latitude * 100) / 100, round(location.longitude * 100) / 100), located = true)
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Anciennes versions Android")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    fun stopLocation() {
        locating = false
        timeout?.cancel()
        timeout = null
        manager?.removeUpdates(listener)
    }

    fun refreshPosition() {
        val app = getApplication<Application>()
        if (app.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED) locate()
        else message = labelText(R.string.error_location_denied)
    }

    /**
     * Demande ponctuelle après accord de localisation approximative dans l’interface.
     * Arrêt à la première position ou après 12 s. Les coordonnées sont arrondies avant [select].
     */
    @Suppress("MissingPermission")
    fun locate() {
        stopLocation()
        followDevice = true
        prefs.edit { putBoolean("followDevice", true) }
        val failure = labelText(R.string.error_location)
        try {
            if (manager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) != true) {
                message = failure
                return
            }
            message = labelText(R.string.location_search)
            manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0L, 0f, listener)
            locating = true
            timeout = viewModelScope.launch {
                delay(12000)
                stopLocation()
                message = failure
            }
        } catch (_: SecurityException) { message = failure }
    }
    override fun onCleared() = stopLocation()
}
