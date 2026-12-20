package fr.bikeweather

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.util.Locale
import org.maplibre.android.style.expressions.Expression
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Polygon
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
                    val data = model.rainGrid?.takeIf { it.isCurrent(place, now()) }
                        ?: withContext(Dispatchers.IO) {
                            val area = Area(place)
                            parseGrid(fetch(area.url()), area, now())
                        }
                    model.rainGrid = data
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

    val intervals = remember(grid, minutes) { grid?.intervals(minutes).orEmpty() }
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
        Box(Modifier.weight(1f)) {
            key(past, retry) {
                RainMap(place, if (past) history[index] else null, grid?.area, interval)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ uri.openUri("https://www.openstreetmap.org/copyright") }) { Text("© OpenStreetMap") }
            if (past) TextButton({ uri.openUri("https://www.rainviewer.com/") }) { Text("© RainViewer") }
            else TextButton({ uri.openUri("https://open-meteo.com/en/licence") }) { Text("© Open-Meteo") }
        }
        if (interval == null) RainLegend() else {
            val amount = interval.localMm?.let { String.format(Locale.FRANCE, "%.2f mm", it) } ?: "inconnu"
            Caption("Au repère · $amount · Grille 36 × 36 km")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption("mm/h")
                listOf(0.5, 1.0, 3.0, 8.0).zip(listOf("<1", "1–3", "3–8", "≥8")).forEach { (rate, text) ->
                    Box(Modifier.padding(start = 8.dp, end = 3.dp).size(10.dp)
                        .background(Color(android.graphics.Color.parseColor(rainColor(rate,60)))))
                    Caption(text)
                }
            }
            if (interval.amounts.any { it == null }) Caption("Gris · prévision manquante")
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
            }) { Text(if (minutes == 60) "Pas · 1 h" else "Pas · $minutes min") }
            TextButton({ playing = false; target = if (past) times.last() else times.first() }) {
                Text(if (past) "Dernière" else "Début")
            }
        }
    }
}

fun historyStep(times: List<Long>): Long? = times.zipWithNext { a,b -> b-a }
    .distinct().singleOrNull()?.takeIf { it > 0 && it % 60 == 0L }?.div(60)

private fun polygons(area: Area, interval: RainInterval): FeatureCollection {
    val minutes = ((interval.end-interval.start)/60).toInt()
    val cells = interval.amounts.mapIndexed { i, amount ->
        val row = i / SIDE
        val col = i % SIDE
        fun point(dx: Double, dy: Double) = Point.fromLngLat(area.lon(col + dx), area.lat(row + dy))
        val ring = listOf(point(-.5,-.5), point(-.5,.5), point(.5,.5), point(.5,-.5), point(-.5,-.5))
        Feature.fromGeometry(Polygon.fromLngLats(listOf(ring))).apply {
            addStringProperty("color",rainColor(amount, minutes))
            addNumberProperty("opacity", if (amount == 0.0) 0.10 else 0.66)
        }
    }
    return FeatureCollection.fromFeatures(cells)
}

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
private fun RainMap(place: Place, frame: Frame?, area: Area?, interval: RainInterval?) {
    val context = LocalContext.current
    val center = remember { CameraUpdateFactory.newLatLngZoom(LatLng(place.lat,place.lon), if (area == null) 8.5 else 9.5) }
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
            m.setMaxZoomPreference(12.0)
            m.setMinZoomPreference(3.0)
            m.moveCamera(center)
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            val base = TileSet("2.2.0", "https://tile.openstreetmap.org/{z}/{x}/{y}.png")
            m.setStyle(Style.Builder().fromJson("""{"version":8,"sources":{},"layers":[]}""")
                .withSource(RasterSource("osm",base,256))
                .withLayer(RasterLayer("streets","osm"))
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
    LaunchedEffect(style, frame, interval) {
        val current = style ?: return@LaunchedEffect
        if (area != null && interval != null) {
            val cells = polygons(area, interval)
            val source = current.getSourceAs<GeoJsonSource>("forecast")
            if (source != null) source.setGeoJson(cells)
            else {
                current.addSource(GeoJsonSource("forecast", cells))
                current.addLayerBelow(FillLayer("precipitation","forecast").withProperties(
                    PropertyFactory.fillColor(Expression.toColor(Expression.get("color"))),
                    PropertyFactory.fillOpacity(Expression.get("opacity")),
                    PropertyFactory.fillOutlineColor("rgba(70,62,107,0.28)")
                ),"pin")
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
        Surface(Modifier.align(Alignment.BottomEnd).padding(6.dp), shape = MaterialTheme.shapes.medium) {
            TextButton({ map?.moveCamera(center) }) { Text("Recentrer") }
        }
    }
}
