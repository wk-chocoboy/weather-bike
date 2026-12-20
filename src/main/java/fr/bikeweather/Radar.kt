package fr.bikeweather

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
fun Radar(place: Place, zone: ZoneId, active: Boolean) {
    var frames by remember { mutableStateOf(emptyList<Frame>()) }
    var index by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var refresh by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Chargement du radar…") }
    val failed by tileError.collectAsState()
    val uri = LocalUriHandler.current
    LaunchedEffect(active, refresh) {
        playing = false
        if (!active) return@LaunchedEffect
        while (true) {
            tileError.value = false
            try {
                frames = withContext(Dispatchers.IO) {
                    observations(fetch("https://api.rainviewer.com/public/weather-maps.json"), now())
                }
                index = frames.lastIndex
                status = if (now()-frames.last().time > 1800) "Dernière observation ancienne." else ""
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                frames = emptyList()
                status = "Radar indisponible. " + networkError(e)
                return@LaunchedEffect
            }
            delay(600_000)
        }
    }
    LaunchedEffect(playing, active, speed, frames, failed) {
        if (failed || !active || frames.size < 2) playing = false
        while (playing) {
            delay(((if (index == frames.lastIndex) 1800 else 950) / speed).toLong())
            index = (index+1) % frames.size
        }
    }
    Column(Modifier.fillMaxSize()) {
        val frame = frames.getOrNull(index)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Radar de pluie", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton({ playing = false; refresh++ }) { Text("Actualiser") }
        }
        if (status.isNotEmpty()) Text(status)
        if (failed) Text("Carte incomplète. Une zone vide ne garantit pas l’absence de pluie.")
        Box(Modifier.weight(1f)) {
            if (active && frame != null) key(refresh, place) {
                RainMap(place, frame)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ uri.openUri("https://www.openstreetmap.org/copyright") }) { Text("© OpenStreetMap") }
            TextButton({ uri.openUri("https://www.rainviewer.com/") }) { Text("© RainViewer") }
        }
        if (frame != null) {
            Caption("Observation · ${time(frame.time, zone,"dd/MM HH:mm z")}")
            RainLegend()
            Slider(index.toFloat(), { playing = false; index = it.roundToInt() },
                valueRange = 0f..frames.lastIndex.coerceAtLeast(1).toFloat(),
                steps = (frames.size-2).coerceAtLeast(0), enabled = frames.size > 1)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Button({
                    if (!playing && index == frames.lastIndex) index = 0
                    playing = !playing
                }, enabled = frames.size > 1 && !failed) { Text(if (playing) "Pause" else "Lire") }
                TextButton({ speed = when (speed) { 1f -> 2f; 2f -> 0.5f; else -> 1f } }) { Text(if (speed == 0.5f) "0,5×" else "${speed.toInt()}×") }
                TextButton({ playing = false; index = frames.lastIndex }) { Text("Dernière image") }
            }
        }
    }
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
private fun RainMap(place: Place, frame: Frame) {
    val context = LocalContext.current
    val center = remember { CameraUpdateFactory.newLatLngZoom(LatLng(place.lat,place.lon), 8.5) }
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
    LaunchedEffect(style, frame) {
        val current = style ?: return@LaunchedEffect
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
