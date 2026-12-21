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

/**
 * État partagé des deux onglets. Le ViewModel survit à la rotation de l’écran.
 * [store] sépare les préférences de l’application de celles des tests Android.
 * La fiche météo et les grilles de [RadarData] ont des durées de validité distinctes.
 */
class WeatherModel(app: Application, store: String) : AndroidViewModel(app) {
    constructor(app: Application) : this(app, "weather")
    private val prefs = app.getSharedPreferences(store, 0)
    var shortRadar by mutableStateOf(prefs.getBoolean("shortRadar", true))
        private set

    fun selectRadar(short: Boolean) {
        shortRadar = short
        prefs.edit { putBoolean("shortRadar", short) }
    }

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
    val radarData = RadarData(app.cacheDir)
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
        if (place != value) {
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

    /**
     * Recalcule les heures disponibles à partir du JSON local avant tout appel réseau.
     * [force] permet de relire la météo avant 30 min. Le délai après HTTP 429 reste prioritaire.
     * Une fiche de moins de 6 h peut servir de secours si elle contient encore l’heure courante.
     */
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

    /**
     * Demande ponctuelle après accord de localisation approximative dans l’interface.
     * Arrêt à la première position ou après 12 s. Les coordonnées sont arrondies avant [select].
     */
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
