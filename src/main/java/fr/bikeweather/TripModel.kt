package fr.bikeweather

import androidx.annotation.StringRes
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.*
import androidx.core.content.edit
import kotlinx.coroutines.*
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Clé personnelle chiffrée avec une clé AES non exportable du Keystore Android.
 * Seuls le vecteur d’initialisation et le texte chiffré sont persistés. */
internal class TripKey(context: Context, store: String) {
    private val alias = "$store.ors"
    private val prefs = context.getSharedPreferences(alias, Context.MODE_PRIVATE)
    // Seule la copie personnelle de test reçoit cet asset avant la signature.
    // Les APK standard conservent la saisie et le stockage chiffré sur l’appareil.
    private val assets = context.assets
    val bundled = store == "weather" && assets.list("")?.contains("ors-personal.txt") == true
    val configured get() = bundled || prefs.contains("encrypted")

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun save(value: String) {
        if (value.isEmpty()) {
            store().deleteEntry(alias)
            prefs.edit { clear() }
            return
        }
        val secret = store().getKey(alias, null) as? SecretKey ?:
            KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            }.generateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret)
        val data = cipher.iv + cipher.doFinal(value.toByteArray())
        prefs.edit { putString("encrypted", Base64.encodeToString(data, Base64.NO_WRAP)) }
    }

    fun read(): String {
        if (bundled) return assets.open("ors-personal.txt").bufferedReader().use { it.readText().trim() }
        val data = Base64.decode(checkNotNull(prefs.getString("encrypted", null)), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, store().getKey(alias, null), GCMParameterSpec(128, data, 0, 12))
        return String(cipher.doFinal(data, 12, data.size - 12), Charsets.UTF_8)
    }
}

internal fun routingError(e: Exception): String = when ((e as? Unavailable)?.status) {
    401, 403 -> labelText(R.string.error_route_denied)
    400, 404, 422 -> labelText(R.string.error_route_invalid)
    429 -> labelText(R.string.error_route_quota)
    else -> labelText(R.string.error_route_service)
}

internal enum class TripPage(@StringRes private val labelRes: Int) {
    EDIT(R.string.common_my_trip), WEATHER(R.string.trip_conditions_title);

    val label get() = labelText(labelRes)
}

/** Adresses et tracé restent en mémoire avec le modèle. Une nouvelle paire invalide
 * le trajet complet. Une actualisation météo réutilise la géométrie existante. */
internal class TripModel(private val key: TripKey, private val scope: CoroutineScope) {
    val bundledKey get() = key.bundled
    var configured by mutableStateOf(key.configured)
        private set
    var from by mutableStateOf<Place?>(null)
        private set
    var to by mutableStateOf<Place?>(null)
        private set
    var route by mutableStateOf<CycleRoute?>(null)
        private set
    var forecasts by mutableStateOf<List<Forecast?>>(emptyList())
        private set
    var air by mutableStateOf<List<AirForecast?>>(emptyList())
        private set
    var loadingAir by mutableStateOf(false)
        private set
    private var airJob: Job? = null
    var pending by mutableStateOf("")
        private set
    var error by mutableStateOf("")
        private set
    var page by mutableStateOf(TripPage.EDIT)
    var departure by mutableLongStateOf(0L)
    var selected by mutableIntStateOf(0)
    var updated = 0L
        private set
    private var job: Job? = null

    suspend fun saveKey(value: String) {
        check(!key.bundled)
        withContext(Dispatchers.IO) { key.save(value) }
        configured = key.configured
        if (!configured) clear() else calculate()
    }

    suspend fun search(term: String) = withContext(Dispatchers.IO) { Ors.search(key.read(), term) }

    fun clear() {
        from = null
        to = null
        departure = 0L
        calculate()
    }

    fun choose(start: Boolean, place: Place) {
        if (start) from = place else to = place
        calculate()
    }

    fun swap() {
        val previous = from
        from = to
        to = previous
        calculate()
    }

    fun calculate() {
        job?.cancel()
        airJob?.cancel()
        air = emptyList()
        loadingAir = false
        pending = ""
        error = ""
        page = TripPage.EDIT
        selected = 0
        forecasts = emptyList()
        route = null
        val a = from ?: return
        val b = to ?: return
        if (a.lat == b.lat && a.lon == b.lon) {
            error = labelText(R.string.error_same_places)
            return
        }
        if (!configured) return
        job = scope.launch {
            pending = labelText(R.string.trip_computing)
            try {
                val path = withContext(Dispatchers.IO) { Ors.route(key.read(), a, b) }
                route = path
                loadWeather(path)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pending = ""
                error = routingError(e)
            }
        }
    }

    fun refresh(stamp: Long, force: Boolean = false) {
        val path = route ?: return
        if (pending.isNotEmpty()) return
        val first = forecasts.firstOrNull()?.hours?.firstOrNull()
        if (!force && (error.isNotEmpty() || stamp - updated in 0..1799 &&
                first != null && stamp - first.time in 0..3599)) return
        job = scope.launch { loadWeather(path) }
    }

    private suspend fun loadWeather(path: CycleRoute) {
        // Les deux séries restent en mémoire avec ce tracé. La tenue n’attend jamais CAMS.
        airJob?.cancel()
        loadingAir = true
        air = emptyList()
        airJob = scope.launch {
            air = try {
                withContext(Dispatchers.IO) { routeAir(path) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            loadingAir = false
        }
        pending = labelText(R.string.weather_loading)
        error = ""
        try {
            forecasts = withContext(Dispatchers.IO) { routeWeather(path) }
            updated = now()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            forecasts = emptyList()
            error = labelText(R.string.error_route_weather, networkError(e))
        }
        pending = ""
    }
}
