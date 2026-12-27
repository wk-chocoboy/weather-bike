package fr.bikeweather

import androidx.annotation.StringRes
import androidx.compose.runtime.*
import kotlinx.coroutines.*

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

// Deux trajets au maximum, en mémoire uniquement. Le sens de parcours compte.
internal class RecentTrips {
    class Entry(val at: Long, val path: CycleRoute) {
        var weather: Pair<Long, List<Forecast?>>? = null
        var air: Pair<Long, List<AirForecast?>>? = null
    }
    private val paths = LinkedHashMap<Pair<Place, Place>, Entry>()
    fun remember(a: Place, b: Place, at: Long, path: CycleRoute): Entry {
        paths.remove(a to b)
        val entry = Entry(at, path)
        paths[a to b] = entry
        if (paths.size > 2) paths.remove(paths.keys.first())
        return entry
    }
    fun find(a: Place, b: Place, stamp: Long): Entry? {
        paths.entries.removeAll { stamp - it.value.at !in 0 until 1800L }
        return paths[a to b]
    }
    fun clear() = paths.clear()
}

internal fun recentTripWeather(stamp: Long, updated: Long, first: Long?) =
    first != null && stamp - first in 0..3599 && !needsWeather(stamp - updated, false)

internal class TripModel(
    private val scope: CoroutineScope,
    private val clock: () -> Long = ::now,
    private val findRoute: suspend (Place, Place) -> CycleRoute = TripRelay::route,
    private val weatherFor: suspend (CycleRoute) -> List<Forecast?> = { routeWeather(it, clock) },
    private val airFor: suspend (CycleRoute) -> List<AirForecast?> = ::routeAir,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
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

    private val paths = RecentTrips()
    private var active: RecentTrips.Entry? = null

    suspend fun search(term: String) = withContext(io) { TripRelay.search(term) }

    fun begin(origin: Place, at: Long = 0L) {
        from = origin
        to = null
        departure = at
        invalidateRoute()
    }

    fun forget() {
        paths.clear()
        invalidateRoute()
        from = null
        to = null
        departure = 0L
        updated = 0L
    }

    fun clear(origin: Place) {
        paths.clear()
        begin(origin)
    }

    fun choose(start: Boolean, place: Place) {
        if (start) from = place else to = place
        invalidateRoute()
    }

    fun swap() {
        val previous = from
        from = to
        to = previous
        invalidateRoute()
    }

    private fun invalidateRoute() {
        job?.cancel()
        airJob?.cancel()
        air = emptyList()
        loadingAir = false
        pending = ""
        error = ""
        page = TripPage.EDIT
        selected = 0
        forecasts = emptyList()
        active = null
        route = null
    }

    fun calculate() {
        invalidateRoute()
        val a = from ?: return
        val b = to ?: return
        if (a.lat == b.lat && a.lon == b.lon) {
            error = labelText(R.string.error_same_places)
            return
        }
        job = scope.launch {
            pending = labelText(R.string.trip_computing)
            try {
                val entry = paths.find(a, b, clock()) ?: withContext(io) {
                    findRoute(a, b)
                }.let { paths.remember(a, b, clock(), it) }
                active = entry
                route = entry.path
                loadWeather(entry)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                pending = ""
                error = routingError(e)
            }
        }
    }

    fun refresh(stamp: Long, force: Boolean = false) {
        val entry = active ?: return
        if (pending.isNotEmpty()) return
        val first = forecasts.firstOrNull()?.hours?.firstOrNull()
        if (!force && error.isNotEmpty()) return
        if (recentTripWeather(stamp, updated, first?.time) && !needsWeather(stamp - updated, force)) return
        job = scope.launch { loadWeather(entry, force) }
    }

    private suspend fun loadWeather(entry: RecentTrips.Entry, force: Boolean = false) {
        // Les deux séries restent en mémoire avec ce tracé. La tenue n’attend jamais CAMS.
        val stamp = clock()
        val path = entry.path
        val savedAir = entry.air?.takeIf { (time, data) ->
            stamp - time in 0..3599 && data.all { it?.covers(stamp) == true }
        }
        if (savedAir != null) {
            air = savedAir.second
            loadingAir = false
        } else if (!loadingAir) {
            loadingAir = true
            air = emptyList()
            airJob = scope.launch {
                air = try {
                    withContext(io) { airFor(path) }.also {
                        entry.air = clock() to it
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    ensureActive()
                    emptyList()
                }
                loadingAir = false
            }
        }
        if (!force) entry.weather?.let { (time, data) ->
            if (data.all { recentTripWeather(stamp, time, it?.hours?.firstOrNull()?.time) }) {
                forecasts = data
                updated = time
                pending = ""
                error = ""
                return
            }
        }
        pending = labelText(R.string.weather_loading)
        error = ""
        try {
            forecasts = withContext(io) { weatherFor(path) }
            updated = clock()
            entry.weather = updated to forecasts
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            forecasts = emptyList()
            error = labelText(R.string.error_route_weather, networkError(e))
        }
        pending = ""
    }
}
