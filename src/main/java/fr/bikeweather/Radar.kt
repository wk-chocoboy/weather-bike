package fr.bikeweather

import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.geojson.Point
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngQuad
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.*
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.sources.*
import java.io.IOException
import java.time.ZoneId
import kotlin.math.roundToInt

data class Frame(val time: Long, val tiles: String)

/**
 * Ne retient que les observations passées, horodatées en secondes Unix.
 * Les tuiles sont ensuite demandées par le moteur de carte. Limiter l’hôte et le chemin
 * évite de charger une adresse arbitraire issue du manifeste distant.
 */
fun observations(raw: String, now: Long): List<Frame> {
    val root = JSONObject(raw)
    val host = root.getString("host").trimEnd('/')
    require(host == "https://tilecache.rainviewer.com")
    val past = root.getJSONObject("radar").getJSONArray("past")
    return buildList {
        for (i in 0 until past.length()) {
            val item = past.getJSONObject(i)
            val stamp = item.getLong("time")
            val path = item.getString("path")
            if (stamp in now-10800..now && path.matches(Regex("/v2/radar/[a-zA-Z0-9_-]+"))) {
                add(Frame(stamp, "$host$path/512/{z}/{x}/{y}/2/1_1.png"))
            }
        }
    }.distinctBy { it.time }.sortedBy { it.time }.takeLast(13).also { require(it.isNotEmpty()) }
}

private val tileError = MutableStateFlow(false)
internal val tileClient by lazy {
    OkHttpClient.Builder().followRedirects(false).addInterceptor { chain ->
        val request = chain.request().newBuilder()
            .header("User-Agent", "BikeWeather/0.1 (Android fr.bikeweather)").build()
        try {
            chain.proceed(request).also {
                if (!it.isSuccessful && it.code != 304) tileError.value = true
            }
        } catch (e: IOException) {
            if (!chain.call().isCanceled()) tileError.value = true
            throw e
        }
    }.build()
}

/** Le choix de départ de l’onglet Aujourd’hui ne décale jamais la frise radar. */
@Composable
fun Radar(place: Place, zone: ZoneId, active: Boolean, model: WeatherModel) {
    var window by rememberSaveable { mutableStateOf(RadarWindow.HALF_HOUR) }
    val short = window != RadarWindow.DAY
    var index by rememberSaveable(window) { mutableIntStateOf(RadarWindow.NOW) }
    var playing by rememberSaveable(window) { mutableStateOf(true) }
    var grid by remember { mutableStateOf<RainGrid?>(null) }
    var hd by remember { mutableStateOf<AromeForecast?>(null) }
    var history by remember { mutableStateOf(emptyList<Frame>()) }
    var projection by remember { mutableStateOf<Projection?>(null) }
    var center by remember { mutableLongStateOf(now() / 60 * 60) }
    var retry by remember { mutableIntStateOf(0) }
    var forecastError by remember { mutableStateOf("") }
    var radarIssue by remember { mutableStateOf("") }
    var checking by remember(active, short, retry) { mutableStateOf(active && short) }
    var clock by remember(active) { mutableLongStateOf(now()) }
    val failed by tileError.collectAsState()
    val uri = LocalUriHandler.current

    LaunchedEffect(active, window, retry) {
        if (!active) return@LaunchedEffect
        tileError.value = false
        center = now() / 60 * 60
        index = RadarWindow.NOW
        while (true) {
            clock = now()
            delay((60 - clock % 60) * 1000)
        }
    }
    // Ne pas décaler une séquence d’une minute en cours de lecture.
    LaunchedEffect(active, playing, index == RadarWindow.NOW, window) {
        if (!active || playing || index != RadarWindow.NOW) return@LaunchedEffect
        while (true) {
            center = now() / 60 * 60
            delay((center + 60 - now()).coerceAtLeast(1L) * 1000)
        }
    }
    // Les deux flux sont indépendants. Une panne radar laisse le modèle utilisable.
    LaunchedEffect(active, short, retry, place) {
        if (!active || !short) return@LaunchedEffect
        // Revalider le manifeste à chaque retour, même si les grilles AROME sont en cache.
        // Un échec transitoire de tuile permet une nouvelle tentative sur la même paire.
        while (true) {
            var retrySoon = false
            try {
                val frames = withContext(Dispatchers.IO) {
                    observations(fetch(RADAR_FEED, revalidate = true), now())
                }
                val latest = frames.last()
                if (latest != projection?.frame) projection = null
                history = frames
                val stamp = now()
                radarIssue = when {
                    stamp - latest.time >= PROJECTION_MINUTES * 60 -> labelText(R.string.error_radar_outdated)
                    motionPair(frames, stamp) == null -> labelText(R.string.error_radar_gap)
                    else -> try {
                        projection = model.radarData.motion.estimate(place, frames)
                        if (projection == null) labelText(R.string.error_radar_motion) else ""
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) {
                        retrySoon = true
                        labelText(R.string.error_radar_tiles)
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                retrySoon = true
                radarIssue = labelText(R.string.error_radar_refresh)
            }
            clock = now()
            checking = false
            val age = history.lastOrNull()?.let { clock - it.time } ?: 1200
            delay(if (retrySoon) 90_000L else (780 - age).coerceIn(90, 600) * 1000)
        }
    }
    LaunchedEffect(active, retry, place) {
        if (!active) return@LaunchedEffect
        while (true) {
            forecastError = ""
            try {
                val data = model.radarData.regional(Area(place))
                hd = try { model.radarData.local(place, data.first) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { null }
                // Après une longue pause, l’ancienne origine peut sortir de la grille.
                if (center < data.first && !playing) center = now() / 60 * 60
                grid = data
                delay((data.first + 900 - now()).coerceAtLeast(1L) * 1000)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                grid = null
                forecastError = networkError(e)
                delay(120_000)
            }
        }
    }

    var stepKm by remember { mutableIntStateOf(coverageSteps.first()) }
    var outside by remember { mutableStateOf(false) }
    var displayed by remember(grid) { mutableStateOf(grid) }
    var zoomError by remember(grid) { mutableStateOf(false) }
    LaunchedEffect(grid, stepKm, active) {
        val local = grid ?: return@LaunchedEffect
        if (!active) return@LaunchedEffect
        zoomError = false
        if (stepKm == local.area.stepKm) displayed = local
        else {
            // Attendre la fin du geste avant de dépenser des points pour une grille plus large.
            delay(450)
            try {
                val wider = model.radarData.regional(Area(place, stepKm))
                if (wider.first == local.first) displayed = wider else zoomError = true
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { zoomError = true }
        }
    }
    val weather = remember(displayed, hd, short) {
        if (short) displayed?.nearRadar(hd).orEmpty() else displayed?.dayRadar(hd).orEmpty()
    }
    val usable = projection?.takeIf { clock - it.frame.time in 0 until PROJECTION_MINUTES * 60L }
    val steps = remember(window, center, history, usable, weather) {
        window.timeline(center, history, usable?.frame?.time, weather)
    }
    val tick = steps[index]
    val next = window.next(index)
    // Au changement de grille, l’ancien cran historique peut avoir expiré.
    // Le retour au début recale toute la boucle sur la minute courante.
    val canPlay = tick != null && (steps[next] != null || next == 0 && weather.isNotEmpty())
    // Laisser la première projection arriver avant de dépasser les premiers crans.
    LaunchedEffect(window, playing, active, canPlay, index, checking) {
        if (!playing || !active || !canPlay) return@LaunchedEffect
        if (checking && index == RadarWindow.NOW) delay(4000)
        delay(if (index == window.lastIndex) 1800 else 950)
        if (next == 0) center = now() / 60 * 60
        index = next
    }
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadarWindow.entries.forEach { option ->
                FilterChip(selected = window == option, onClick = { window = option },
                    label = { Text(option.label) })
            }
            if (failed || forecastError.isNotEmpty()) {
                TextButton({ retry++ }, contentPadding = PaddingValues(2.dp)) { Text(stringResource(R.string.action_retry)) }
            }
        }
        if (short) {
            val age = history.lastOrNull()?.let { (clock - it.time).coerceAtLeast(0L) / 60 }
            val issue = when {
                checking -> stringResource(R.string.radar_refreshing)
                age != null && age >= PROJECTION_MINUTES -> stringResource(R.string.error_radar_outdated)
                else -> radarIssue
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Caption(listOfNotNull(age?.let { stringResource(R.string.radar_age, it) },
                    issue.takeIf { it.isNotEmpty() }).joinToString(" · "), Modifier.weight(1f))
                if (!checking && issue.isNotEmpty() && !failed && forecastError.isEmpty()) {
                    TextButton({ retry++ }, contentPadding = PaddingValues(3.dp)) { Text(stringResource(R.string.action_retry)) }
                }
            }
        }
        if (tick == null || !active) {
            if (forecastError.isNotEmpty()) Text(forecastError)
            else LinearProgressIndicator(Modifier.fillMaxWidth())
            if (index != RadarWindow.NOW) TextButton({
                index = RadarWindow.NOW
            }) { Text(stringResource(R.string.common_now)) }
            return@Column
        }
        val interval = remember(tick, weather, short) {
            (tick as? RadarStep.Model)?.let { if (short) it.estimate(weather) else weather[it.index] }
        }
        val duration = interval?.let { ((it.end - it.start) / 60).toInt() }
        val period = time(tick.time, zone)
        val kind = when (tick) {
            is RadarStep.Observed -> stringResource(R.string.radar_observed)
            is RadarStep.Projected -> stringResource(R.string.radar_projection, tick.minutes)
            is RadarStep.Model -> if (short) stringResource(R.string.radar_quarter_hour) else stringResource(R.string.radar_hourly)
        }
        when {
            failed -> Caption(stringResource(R.string.error_map_partial))
            forecastError.isNotEmpty() -> Caption(stringResource(R.string.error_forecast))
        }
        Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large)) {
            key(retry) {
                RainMap(place, tick, projection, displayed?.area, interval) { step, beyond ->
                    stepKm = step
                    outside = beyond
                }
            }
            if (interval != null) {
                val warning = when {
                    zoomError -> stringResource(R.string.error_extension)
                    displayed?.area?.stepKm != stepKm -> stringResource(R.string.radar_loading)
                    outside -> stringResource(R.string.radar_coverage)
                    else -> null
                }
                if (warning != null) Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 62.dp),
                    color = Ink.copy(alpha = 0.9f), contentColor = Color.White) {
                    Text(warning, Modifier.padding(6.dp), fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ uri.openUri("https://www.openstreetmap.org/copyright") }) { Text(stringResource(R.string.credit_osm)) }
            if (interval == null) TextButton({ uri.openUri("https://www.rainviewer.com/") }) { Text(stringResource(R.string.credit_rainviewer)) }
            else TextButton({ uri.openUri("https://open-meteo.com/en/licence") }) { Text(stringResource(R.string.credit_open_meteo)) }
        }
        RainLegend()
        Caption(stringResource(R.string.radar_snow_legend))
        if (interval == null) {
            val stamp = if (tick is RadarStep.Projected) tick.frame.time else tick.time
            Caption(stringResource(R.string.radar_observation, time(stamp, zone)))
        } else {
            val amount = interval.localMm?.let {
                if (short) String.format(Locale.FRANCE, stringResource(R.string.radar_rate), it * 4)
                else String.format(Locale.FRANCE, stringResource(R.string.radar_amount), it)
            } ?: stringResource(R.string.radar_unknown)
            val source = when {
                interval.hd == null -> stringResource(R.string.radar_regional, displayed?.area?.stepKm ?: stringResource(R.string.common_missing))
                duration == 60 -> stringResource(R.string.radar_hd_source)
                else -> stringResource(R.string.radar_pi_source)
            }
            Caption(stringResource(R.string.common_pair, amount, source))
            if (interval.amounts.any { it == null }) Caption(stringResource(R.string.radar_rain_missing))
        }
        RadarControls(window, index, period, kind, tick.time, zone, playing, canPlay,
            if (!short && interval != null) stringResource(R.string.common_interval, time(interval.start, zone), time(interval.end, zone))
            else null,
            onSeek = { playing = false; index = it },
            onToggle = {
                if (!playing && index == window.lastIndex) {
                    center = now() / 60 * 60
                    index = window.next(index)
                }
                playing = !playing
            })
    }
}

/** Le curseur est discret. Le premier cran (historique) reste accessible au toucher. */
@Composable
internal fun RadarControls(window: RadarWindow, index: Int, period: String, kind: String,
                           stamp: Long, zone: ZoneId, playing: Boolean, canPlay: Boolean,
                           accumulation: String?, onSeek: (Int) -> Unit, onToggle: () -> Unit) {
    val offset = index - RadarWindow.NOW
    val position = when (offset) {
        -1 -> stringResource(R.string.radar_earlier, window.stepLabel)
        0 -> stringResource(R.string.common_now)
        else -> if (window == RadarWindow.DAY) stringResource(R.string.radar_later_hours, offset) else stringResource(R.string.radar_later_minutes, offset * window.minutes)
    }
    Slider(index.toFloat(), { onSeek(it.roundToInt()) },
        modifier = Modifier.semantics {
            contentDescription = labelText(R.string.radar_time_control)
            stateDescription = labelText(R.string.radar_time_description, position, period, kind)
        },
        valueRange = 0f..window.lastIndex.toFloat(), steps = window.lastIndex - 1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Caption(stringResource(R.string.radar_earlier, window.stepLabel))
        Caption(stringResource(R.string.radar_step, window.stepLabel))
        Caption(stringResource(R.string.radar_later, window.label))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledIconButton(onClick = onToggle, enabled = canPlay) {
            Icon(painterResource(if (playing && canPlay) R.drawable.pause else R.drawable.play),
                if (playing && canPlay) stringResource(R.string.action_pause) else stringResource(R.string.action_play))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(period, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text(position, color = Purple, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Caption(if (accumulation == null) kind else stringResource(R.string.radar_model, accumulation))
        }
        Text(stringResource(R.string.radar_counter, index + 1, window.lastIndex + 1), color = Purple, fontWeight = FontWeight.Bold)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Caption(time(stamp, zone, "dd/MM z"))
        TextButton({ onSeek(RadarWindow.NOW) }) { Text(stringResource(R.string.common_now)) }
    }
}

/** Repères qualitatifs communs. Les échos radar ne sont pas des cumuls en mm. */
@Composable
private fun RainLegend() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Caption(stringResource(R.string.radar_weak))
        Caption(stringResource(R.string.radar_moderate))
        Caption(stringResource(R.string.radar_heavy))
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(MaterialTheme.shapes.small)) {
        rainColors.forEach { color ->
            Box(Modifier.weight(1f).height(9.dp).background(Color(color)))
        }
    }
}

private data class Quad(val north: Double, val east: Double, val south: Double, val west: Double) {
    fun coordinates() = LatLngQuad(LatLng(north, west), LatLng(north, east),
        LatLng(south, east), LatLng(south, west))
    fun covers(other: Quad) = north >= other.north && south <= other.south &&
        east >= other.east && west <= other.west && other.east >= other.west
}

/**
 * Garde la même vue MapLibre pendant la lecture. DisposableEffect libère sa surface native.
 * Les observations utilisent des tuiles distantes. Les deux autres produits utilisent
 * une image géoréférencée sous le repère, avec des limites propres à chaque produit.
 */
@Composable
private fun RainMap(place: Place, tick: RadarStep, projection: Projection?, area: Area?, interval: RainInterval?,
                    onCoverage: (Int, Boolean) -> Unit) {
    val reportCoverage by rememberUpdatedState(onCoverage)
    val context = LocalContext.current
    val center = remember { CameraUpdateFactory.newLatLngZoom(LatLng(place.lat,place.lon), 10.0) }
    var visible by remember { mutableStateOf<Quad?>(null) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    val view = remember {
        MapLibre.getInstance(context.applicationContext)
        HttpRequestUtil.setOkHttpClient(tileClient)
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true).setPrefetchZoomDelta(0)
        MapView(context, options).apply { onCreate(null) }
    }
    DisposableEffect(view) {
        var alive = true
        view.onStart()
        view.onResume()
        view.getMapAsync { m ->
            if (!alive) return@getMapAsync
            map = m
            m.setMaxZoomPreference(13.0)
            m.setMinZoomPreference(5.0)
            fun updateCoverage() {
                if (!alive || view.width == 0 || view.height == 0) return
                val bounds = m.projection.visibleRegion.latLngBounds
                visible = Quad(bounds.latitudeNorth, bounds.longitudeEast,
                    bounds.latitudeSouth, bounds.longitudeWest)
                val step = coverageSteps.firstOrNull {
                    Area(place, it).covers(bounds.latitudeNorth, bounds.longitudeEast,
                        bounds.latitudeSouth, bounds.longitudeWest)
                }
                reportCoverage(step ?: coverageSteps.last(), step == null)
            }
            m.addOnCameraIdleListener { updateCoverage() }
            view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateCoverage() }
            view.post { updateCoverage() }
            m.moveCamera(center)
            m.uiSettings.isZoomGesturesEnabled = true
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            val base = TileSet("2.2.0", "https://tile.openstreetmap.org/{z}/{x}/{y}.png")
            m.setStyle(Style.Builder().fromJson("""{"version":8,"sources":{},"layers":[]}""")
                .withSource(RasterSource("osm",base,256))
                .withLayer(RasterLayer("streets","osm").withProperties(
                    PropertyFactory.rasterSaturation(-0.75f), PropertyFactory.rasterContrast(0.25f),
                    PropertyFactory.rasterBrightnessMax(0.93f)))
                .withSource(GeoJsonSource("place", Point.fromLngLat(place.lon,place.lat)))
                .withLayer(CircleLayer("pin","place").withProperties(
                    PropertyFactory.circleRadius(7f), PropertyFactory.circleColor("#191826"),
                    PropertyFactory.circleStrokeColor("#ffffff"), PropertyFactory.circleStrokeWidth(3f)
                ))) { if (alive) style = it }
        }
        onDispose {
            alive = false
            view.onPause()
            view.onStop()
            view.onDestroy()
        }
    }
    val frame = (tick as? RadarStep.Observed)?.frame
    val shift = (tick as? RadarStep.Projected)?.minutes?.div(10.0)
    val projected = projection?.takeIf { shift != null }
    val shiftedBounds = remember(projected, shift) {
        if (projected == null || shift == null) null else {
            val x = projected.motion.dx * shift
            val y = projected.motion.dy * shift
            with(projected.patch) {
                Quad(lat(y), lon(x + PATCH), lat(y + PATCH), lon(x))
            }
        }
    }
    LaunchedEffect(style, frame, shiftedBounds, projected, area, interval) {
        val current = style ?: return@LaunchedEffect
        val id = frame?.let { "rain-${it.time}" }
        // Un seul produit météo à la fois, sans recréer la caméra.
        current.layers.map { it.id }.filter { it.startsWith("rain-") && it != id }.forEach {
            current.removeLayer(it)
            current.removeSource(it)
        }
        if (frame != null && id != null) {
            if (current.getSource("overlay") != null) {
                current.removeLayer("precipitation")
                current.removeSource("overlay")
            }
            if (current.getSource(id) == null) {
                val tiles = TileSet("2.2.0", frame.tiles).apply { setMaxZoom(7f) }
                current.addSource(RasterSource(id, tiles, 512))
                current.addLayerBelow(RasterLayer(id, id).withProperties(
                    PropertyFactory.rasterOpacity(0.78f), PropertyFactory.rasterFadeDuration(0f)), "pin")
            }
            return@LaunchedEffect
        }

        val bounds: Quad
        val image: Bitmap
        if (projected != null && shiftedBounds != null) {
            bounds = shiftedBounds
            image = Bitmap.createBitmap(projected.pixels, PATCH, PATCH, Bitmap.Config.ARGB_8888)
        } else if (area != null && interval != null) {
            bounds = Quad(area.lat(-0.5), area.lon(SIDE - 0.5), area.lat(SIDE - 0.5), area.lon(-0.5))
            image = withContext(Dispatchers.Default) {
                Bitmap.createBitmap(interval.pixels(area), IMAGE_SIDE, IMAGE_SIDE, Bitmap.Config.ARGB_8888)
            }
        } else return@LaunchedEffect
        val source = current.getSourceAs<ImageSource>("overlay")
        val opacity = PropertyFactory.rasterOpacity(if (projected != null) 0.78f else 1f)
        if (source != null) {
            source.setCoordinates(bounds.coordinates())
            source.setImage(image)
            current.getLayerAs<RasterLayer>("precipitation")?.setProperties(opacity)
        } else {
            current.addSource(ImageSource("overlay", bounds.coordinates(), image))
            current.addLayerBelow(RasterLayer("precipitation", "overlay").withProperties(
                opacity, PropertyFactory.rasterFadeDuration(0f)), "pin")
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        if (shiftedBounds != null && visible?.let { !shiftedBounds.covers(it) } == true) {
            Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 62.dp),
                color = Ink.copy(alpha = 0.9f), contentColor = Color.White) {
                Text(stringResource(R.string.radar_local), Modifier.padding(6.dp), fontSize = 12.sp)
            }
        }
        Surface(Modifier.align(Alignment.TopStart).padding(8.dp),
            color = Color(0xee11647d), contentColor = Color.White, shape = MaterialTheme.shapes.medium) {
            Column {
                for (delta in listOf(1.0, -1.0)) {
                    val label = if (delta > 0) stringResource(R.string.action_zoom_in) else stringResource(R.string.action_zoom_out)
                    IconButton(onClick = { map?.easeCamera(CameraUpdateFactory.zoomBy(delta), 300) },
                        modifier = Modifier.semantics { contentDescription = label }) {
                        Text(if (delta > 0) stringResource(R.string.common_plus) else stringResource(R.string.common_minus), fontSize = 26.sp)
                    }
                }
            }
        }
        Surface(Modifier.align(Alignment.BottomEnd).padding(6.dp), shape = MaterialTheme.shapes.medium) {
            TextButton({ map?.easeCamera(center, 450) }) { Text(stringResource(R.string.action_recenter)) }
        }
    }
}
