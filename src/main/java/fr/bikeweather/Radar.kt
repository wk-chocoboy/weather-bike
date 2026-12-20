package fr.bikeweather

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

@Composable
fun Radar(place: Place, zone: ZoneId, active: Boolean, departure: Long, model: WeatherModel) {
    var past by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableIntStateOf(15) }
    var target by rememberSaveable { mutableLongStateOf(departure) }
    var playing by remember { mutableStateOf(false) }
    var grid by remember { mutableStateOf<RainGrid?>(null) }
    var hd by remember { mutableStateOf<AromeForecast?>(null) }
    var history by remember { mutableStateOf(emptyList<Frame>()) }
    var retry by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    val failed by tileError.collectAsState()
    val uri = LocalUriHandler.current
    LaunchedEffect(active, past, retry) {
        playing = false
        if (!active) return@LaunchedEffect
        while (true) {
            error = ""
            tileError.value = false
            try {
                if (past) {
                    history = withContext(Dispatchers.IO) {
                        observations(fetch("https://api.rainviewer.com/public/weather-maps.json"), now())
                    }
                    target = history.last().time
                    delay(600_000)
                } else {
                    val data = model.radarData.regional(Area(place))
                    hd = try { model.radarData.local(place, data.first) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { null }
                    grid = data
                    delay((data.first + 900 - now()).coerceAtLeast(1L) * 1000)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                history = emptyList()
                grid = null
                playing = false
                error = networkError(e)
                return@LaunchedEffect
            }
        }
    }

    var stepKm by remember(past) { mutableIntStateOf(coverageSteps.first()) }
    var outside by remember(past) { mutableStateOf(false) }
    var displayed by remember(grid) { mutableStateOf(grid) }
    var zoomError by remember(grid) { mutableStateOf(false) }
    LaunchedEffect(grid, stepKm, active) {
        val local = grid ?: return@LaunchedEffect
        if (!active) return@LaunchedEffect
        zoomError = false
        if (stepKm == local.area.stepKm) displayed = local
        else {
            // Les gestes intermédiaires ne déclenchent pas de requête.
            delay(450)
            try {
                val wider = model.radarData.regional(Area(place, stepKm))
                if (wider.first == local.first) displayed = wider else zoomError = true
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { zoomError = true }
        }
    }
    val detail = remember(grid, hd, minutes) {
        grid?.let { hd?.frames(it.first, minutes) }.orEmpty()
    }
    val intervals = remember(grid, minutes, detail) { grid?.intervals(minutes, detail).orEmpty() }
    val weather = if (displayed === grid) intervals else
        remember(displayed, minutes, detail) { displayed?.intervals(minutes, detail).orEmpty() }
    val times = remember(past, history, intervals) {
        if (past) history.map { it.time } else intervals.map { it.start }
    }
    val index = times.indexOfLast { it <= target }.coerceAtLeast(0)
    val tick = times.getOrNull(index)
    val step = if (past) historyStep(times) else minutes
    LaunchedEffect(playing, active, times, failed) {
        if (!active || times.size < 2 || failed) playing = false
        while (playing) {
            val current = times.indexOfLast { it <= target }.coerceAtLeast(0)
            delay(if (current == times.lastIndex) 1800 else 950)
            target = times[(current + 1) % times.size]
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Prévisions", "Historique").forEachIndexed { i, label ->
                FilterChip(selected = past == (i == 1), onClick = {
                    if (past != (i == 1)) {
                        playing = false
                        past = i == 1
                        target = departure
                        error = ""
                        history = emptyList()
                        grid = null
                    }
                }, label = { Text(label) })
            }
        }
        if (error.isNotEmpty()) {
            Text(error)
            Button({ retry++ }) { Text("Réessayer") }
            return@Column
        }
        if (tick == null || !active) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Column
        }
        val interval = if (past) null else intervals[index]
        val duration = interval?.let { ((it.end - it.start) / 60).toInt() }
        val last = if (past) times.last() else intervals.last().end
        val period = if (interval == null) time(tick,zone)
            else "${time(tick,zone)} – ${time(interval.end,zone)}"
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(period, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Caption("${if (past) "Observé" else "Prévu"} · ${time(tick, zone, "dd/MM z")}")
            }
            Text("${index + 1} / ${times.size}", color = Purple, fontWeight = FontWeight.Bold)
        }
        if (failed) Caption("Carte incomplète. Une zone vide ne garantit pas l’absence de pluie.")
        if (past && now()-times.last() > 1800) Caption("Dernière observation ancienne.")
        val shown = weather.getOrNull(index)
        Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large)) {
            key(past, retry) {
                RainMap(place, history.getOrNull(index), displayed?.area, shown) { step, beyond ->
                    stepKm = step
                    outside = beyond
                }
            }
            if (!past) {
                val warning = when {
                    zoomError -> "Extension indisponible · couverture partielle"
                    displayed?.area?.stepKm != stepKm -> "Chargement de la zone…"
                    outside -> "Hors zone · couverture partielle"
                    else -> null
                }
                if (warning != null) Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 62.dp),
                    color = Ink.copy(alpha = 0.9f), contentColor = Color.White) {
                    Text(warning, Modifier.padding(6.dp), fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ uri.openUri("https://www.openstreetmap.org/copyright") }) { Text("© OpenStreetMap") }
            if (past) TextButton({ uri.openUri("https://www.rainviewer.com/") }) { Text("© RainViewer") }
            else TextButton({ uri.openUri("https://open-meteo.com/en/licence") }) { Text("© Open-Meteo") }
        }
        if (interval == null) RainLegend() else {
            val amount = interval.localMm?.let { String.format(Locale.FRANCE, "%.2f mm", it) } ?: "inconnu"
            val source = if (interval.hd != null) "AROME HD · Météo-France" else "Régional · ${displayed?.area?.stepKm} km"
            Caption("Repère · $amount · $source")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (shown?.clouds?.any { it != null } == true) {
                    Box(Modifier.size(12.dp).background(Color(0xffa4a2a5)))
                    Caption("Nuages")
                }
                Caption("0,06")
                Row(Modifier.weight(1f)) {
                    rainBands.forEach { rate ->
                        Box(Modifier.weight(1f).height(10.dp).background(Color(rainColor(rate,60))))
                    }
                }
                Caption("≥ 15 mm/h")
            }
            if (shown?.amounts?.any { it == null } == true) Caption("Brun · pluie inconnue")
        }
        Slider(index.toFloat(), { playing = false; target = times[it.roundToInt()] },
            modifier = Modifier.semantics { contentDescription = "Heure de la carte"; stateDescription = period },
            valueRange = 0f..times.lastIndex.coerceAtLeast(1).toFloat(),
            steps = (times.size-2).coerceAtLeast(0), enabled = times.size > 1)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Caption(time(times.first(), zone, "dd/MM HH:mm"))
            Caption(time(last, zone, "dd/MM HH:mm"))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Button({
                if (!playing && index == times.lastIndex) target = times.first()
                playing = !playing
            }, enabled = times.size > 1 && !failed) { Text(if (playing) "Pause" else "Lire") }
            if (past) Caption(step?.let { "Pas · $it min" } ?: "Pas variable")
            else TextButton({
                playing = false
                target = tick
                minutes = when (minutes) { 15 -> 30; 30 -> 60; else -> 15 }
            }) {
                Text(when {
                    duration != 60 -> "Pas · $duration min"
                    minutes != 60 && interval?.hd != null -> "$minutes min → 1 h"
                    else -> "Pas · 1 h"
                })
            }
            TextButton({ playing = false; target = if (past) times.last() else times.first() }) {
                Text(if (past) "Dernière" else "Début")
            }
        }
    }
}

fun historyStep(times: List<Long>): Long? = times.zipWithNext { a,b -> b-a }
    .distinct().singleOrNull()?.takeIf { it > 0 && it % 60 == 0L }?.div(60)

// RainViewer Universal Blue, pluie de 15 à 55 dBZ par pas de 5.
// Les échos neigeux ont leur propre palette, aussi affichée par l’option 1_1.
private val rainColors = listOf(
    0xff88ddee, 0xff00a3e0, 0xff0077aa, 0xff005588, 0xffffee00,
    0xffffaa00, 0xffff4400, 0xffc10000, 0xffffaaff
)

@Composable
private fun RainLegend() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Caption("Pluie faible")
        Row(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            rainColors.forEach { color ->
                Box(Modifier.weight(1f).height(9.dp).background(Color(color)))
            }
        }
        Caption("Forte")
    }
    Caption("Neige · cyan à bleu vif")
}

@Composable
private fun RainMap(place: Place, frame: Frame?, area: Area?, interval: RainInterval?,
                    onCoverage: (Int, Boolean) -> Unit) {
    val reportCoverage by rememberUpdatedState(onCoverage)
    val context = LocalContext.current
    val center = remember { CameraUpdateFactory.newLatLngZoom(LatLng(place.lat,place.lon), if (area == null) 8.5 else 10.0) }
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
            m.setMinZoomPreference(if (area == null) 3.0 else 5.0)
            if (area != null) {
                fun updateCoverage() {
                    if (!alive || view.width == 0 || view.height == 0) return
                    val bounds = m.projection.visibleRegion.latLngBounds
                    val step = coverageSteps.firstOrNull {
                        Area(place, it).covers(bounds.latitudeNorth, bounds.longitudeEast,
                            bounds.latitudeSouth, bounds.longitudeWest)
                    }
                    reportCoverage(step ?: coverageSteps.last(), step == null)
                }
                m.addOnCameraIdleListener { updateCoverage() }
                view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateCoverage() }
                view.post { updateCoverage() }
            }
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
    LaunchedEffect(style, frame, area, interval) {
        val current = style ?: return@LaunchedEffect
        if (area != null && interval != null) {
            val image = withContext(Dispatchers.Default) {
                Bitmap.createBitmap(interval.pixels(area), IMAGE_SIDE, IMAGE_SIDE, Bitmap.Config.ARGB_8888)
            }
            val north = area.lat(-0.5)
            val south = area.lat(SIDE - 0.5)
            val west = area.lon(-0.5)
            val east = area.lon(SIDE - 0.5)
            val bounds = LatLngQuad(LatLng(north, west), LatLng(north, east),
                LatLng(south, east), LatLng(south, west))
            val source = current.getSourceAs<ImageSource>("forecast")
            if (source != null) {
                source.setCoordinates(bounds)
                source.setImage(image)
            } else {
                current.addSource(ImageSource("forecast", bounds, image))
                current.addLayerBelow(RasterLayer("precipitation","forecast").withProperties(
                    PropertyFactory.rasterFadeDuration(0f)), "pin")
            }
            return@LaunchedEffect
        }
        if (frame == null) return@LaunchedEffect
        val id = "rain-${frame.time}"
        if (current.getSource(id) == null) {
            val tiles = TileSet("2.2.0",frame.tiles).apply { setMaxZoom(7f) }
            current.addSource(RasterSource(id,tiles,512))
            current.addLayerBelow(RasterLayer(id,id).withProperties(
                PropertyFactory.rasterOpacity(0.78f), PropertyFactory.rasterFadeDuration(0f)), "pin")
        }
        // Une seule couche visible, sans téléchargement anticipé des autres images.
        current.layers.map { it.id }.filter { it.startsWith("rain-") && it != id }.forEach {
            current.removeLayer(it)
            current.removeSource(it)
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        Surface(Modifier.align(Alignment.TopStart).padding(8.dp),
            color = Color(0xee11647d), contentColor = Color.White, shape = MaterialTheme.shapes.medium) {
            Column {
                for (delta in listOf(1.0, -1.0)) {
                    val label = if (delta > 0) "Zoom avant" else "Zoom arrière"
                    IconButton(onClick = { map?.easeCamera(CameraUpdateFactory.zoomBy(delta), 300) },
                        modifier = Modifier.semantics { contentDescription = label }) {
                        Text(if (delta > 0) "+" else "−", fontSize = 26.sp)
                    }
                }
            }
        }
        Surface(Modifier.align(Alignment.BottomEnd).padding(6.dp), shape = MaterialTheme.shapes.medium) {
            TextButton({ map?.easeCamera(center, 450) }) { Text("Recentrer") }
        }
    }
}
