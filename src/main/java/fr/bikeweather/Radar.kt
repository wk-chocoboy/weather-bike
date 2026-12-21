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

/**
 * Pilote les vues 2 h et 24 h. [active] suit le cycle de vie de l’activité.
 * Le curseur conserve un instant, car le nombre et la durée des images peuvent changer
 * lors d’une actualisation ou d’un changement de pas. [departure] initialise la vue 24 h.
 */
@Composable
fun Radar(place: Place, zone: ZoneId, active: Boolean, departure: Long, model: WeatherModel) {
    val short = model.shortRadar
    var minutes by rememberSaveable { mutableIntStateOf(15) }
    var target by rememberSaveable(short) { mutableStateOf<Long?>(if (short) null else departure) }
    var playing by remember { mutableStateOf(false) }
    var grid by remember { mutableStateOf<RainGrid?>(null) }
    var hd by remember { mutableStateOf<AromeForecast?>(null) }
    var history by remember { mutableStateOf(emptyList<Frame>()) }
    var projection by remember { mutableStateOf<Projection?>(null) }
    var center by remember { mutableLongStateOf(now() / 60 * 60) }
    var retry by remember { mutableIntStateOf(0) }
    var forecastError by remember { mutableStateOf("") }
    var measuring by remember { mutableStateOf(false) }
    var radarError by remember { mutableStateOf(false) }
    val failed by tileError.collectAsState()
    val uri = LocalUriHandler.current

    LaunchedEffect(active, short, retry) {
        playing = false
        if (!active) return@LaunchedEffect
        tileError.value = false
        if (!short) return@LaunchedEffect
        while (true) {
            center = now() / 60 * 60
            delay((center + 60 - now()).coerceAtLeast(1L) * 1000)
        }
    }
    // Les deux flux sont indépendants. Une panne radar laisse le modèle utilisable.
    LaunchedEffect(active, short, retry, place) {
        if (!active || !short) return@LaunchedEffect
        while (true) {
            try {
                val frames = withContext(Dispatchers.IO) {
                    observations(fetch("https://api.rainviewer.com/public/weather-maps.json"), now())
                }
                history = frames
                radarError = false
                if (projection?.frame != frames.last()) projection = null
                measuring = true
                projection = try {
                    model.radarData.motion.estimate(place, frames)
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { null }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { radarError = true }
            measuring = false
            val age = history.lastOrNull()?.let { now() - it.time } ?: 1200
            delay(if (radarError) 120_000L else (900 - age).coerceIn(120, 600) * 1000)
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
    val detail = remember(grid, hd, minutes, short) {
        if (short) emptyList() else grid?.let { hd?.frames(it.first, minutes) }.orEmpty()
    }
    val weather = remember(displayed, hd, minutes, detail, short) {
        if (short) displayed?.nextHour(hd).orEmpty()
        else displayed?.intervals(minutes, detail).orEmpty()
    }
    val steps = remember(short, center, history, projection, weather) {
        if (short) twoHours(center, history, projection?.frame?.time, weather)
        else weather.mapIndexed { i, interval -> RadarStep.Model(interval.start, i) }
    }
    val times = remember(steps) { steps.map { it.time } }
    val index = if (short) {
        val selected = target
        if (selected == null) {
            val current = steps.indexOfLast { it is RadarStep.Observed }
            if (current >= 0 && center - steps[current].time <= 1200) current
            else steps.indexOfFirst { it is RadarStep.Model }.takeIf { it >= 0 } ?: current.coerceAtLeast(0)
        }
        else times.indices.minByOrNull { kotlin.math.abs(times[it] - selected) } ?: 0
    } else times.indexOfLast { it <= (target ?: departure) }.coerceAtLeast(0)
    val tick = steps.getOrNull(index)
    // La boucle de lecture doit voir le dernier index sans redémarrer à chaque image.
    val currentIndex by rememberUpdatedState(index)
    LaunchedEffect(playing, active, times, failed) {
        if (!active || times.size < 2 || failed) playing = false
        while (playing) {
            val current = currentIndex
            delay(if (current == times.lastIndex) 1800 else 950)
            target = times[(current + 1) % times.size]
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("2 h", "24 h").forEachIndexed { i, label ->
                FilterChip(selected = short == (i == 0), onClick = {
                    playing = false
                    model.selectRadar(i == 0)
                }, label = { Text(label) })
            }
            if (failed || forecastError.isNotEmpty() || short && radarError) {
                TextButton({ retry++ }) { Text("Réessayer") }
            } else if (short && history.isNotEmpty() && !measuring && steps.none { it is RadarStep.Projected }) {
                Caption("Sans extrapolation")
            }
        }
        if (tick == null || !active) {
            if (forecastError.isNotEmpty()) Text(forecastError)
            else LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Column
        }
        val interval = (tick as? RadarStep.Model)?.let { weather[it.index] }
        val duration = interval?.let { ((it.end - it.start) / 60).toInt() }
        val period = if (short || interval == null) time(tick.time, zone)
            else "${time(interval.start, zone)} – ${time(interval.end, zone)}"
        val kind = when (tick) {
            is RadarStep.Observed -> "Observé"
            is RadarStep.Projected -> "Extrapolé +${tick.minutes} min"
            is RadarStep.Model -> if (short && interval != null)
                "Prévu · ${time(interval.start, zone)} – ${time(interval.end, zone)}" else "Prévu"
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(period, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Caption(if (short && interval != null) kind else "$kind · ${time(tick.time, zone, "dd/MM z")}")
            }
            Text("${index + 1} / ${times.size}", color = Purple, fontWeight = FontWeight.Bold)
        }
        when {
            failed -> Caption("Carte incomplète. Une zone vide ne garantit pas l’absence de pluie.")
            forecastError.isNotEmpty() -> Caption("Prévisions indisponibles")
            short && radarError -> Caption("Radar indisponible · actualisation en attente")
            short && history.isNotEmpty() && center - history.last().time > 1200 ->
                Caption("Radar ancien · dernière image à ${time(history.last().time, zone)}")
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
            if (interval == null) TextButton({ uri.openUri("https://www.rainviewer.com/") }) { Text("© RainViewer") }
            else TextButton({ uri.openUri("https://open-meteo.com/en/licence") }) { Text("© Open-Meteo") }
        }
        if (interval == null) RainLegend() else {
            val amount = interval.localMm?.let { String.format(Locale.FRANCE, "%.2f mm", it) } ?: "inconnu"
            val source = when {
                interval.hd == null -> "Régional · ${displayed?.area?.stepKm} km"
                duration == 60 -> "AROME HD · Météo-France"
                else -> "AROME-PI · Météo-France"
            }
            Caption("Repère · $amount · $source")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (interval.clouds.any { it != null }) {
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
            if (interval.amounts.any { it == null }) Caption("Brun · pluie inconnue")
        }
        val slider = Modifier.semantics {
            contentDescription = "Heure de la carte"
            stateDescription = "$kind · $period"
        }
        if (short) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Slider((tick.time - center).toFloat(), { delta ->
                    playing = false
                    target = times.minBy { kotlin.math.abs(it - center - delta.roundToInt()) }
                }, modifier = slider, valueRange = -3600f..3600f, enabled = times.size > 1)
                Box(Modifier.width(2.dp).height(24.dp).background(Ink))
            }
            Box(Modifier.fillMaxWidth()) {
                Caption(time(center - 3600, zone), Modifier.align(Alignment.CenterStart))
                Caption("Maintenant · ${time(center, zone)}", Modifier.align(Alignment.Center))
                Caption(time(center + 3600, zone), Modifier.align(Alignment.CenterEnd))
            }
        } else {
            Slider(index.toFloat(), { playing = false; target = times[it.roundToInt()] },
                modifier = slider, valueRange = 0f..times.lastIndex.coerceAtLeast(1).toFloat(),
                steps = (times.size - 2).coerceAtLeast(0), enabled = times.size > 1)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Caption(time(times.first(), zone, "dd/MM HH:mm"))
                Caption(time(weather.last().end, zone, "dd/MM HH:mm"))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Button({
                if (!playing && index == times.lastIndex) target = times.first()
                playing = !playing
            }, enabled = times.size > 1 && !failed) { Text(if (playing) "Pause" else "Lire") }
            if (short) {
                val step = duration?.toLong() ?: historyStep(history.map { it.time })
                Caption(step?.let { "Pas · $it min" } ?: "Pas variable")
            } else TextButton({
                playing = false
                target = tick.time
                minutes = when (minutes) { 15 -> 30; 30 -> 60; else -> 15 }
            }) {
                Text(when {
                    duration != 60 -> "Pas · $duration min"
                    minutes != 60 && interval?.hd != null -> "$minutes min → 1 h"
                    else -> "Pas · 1 h"
                })
            }
            TextButton({ playing = false; target = if (short) null else times.first() }) {
                Text(if (short) "Actuel" else "Début")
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
    val shift = (tick as? RadarStep.Projected)?.minutes?.div(10)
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
                Text("Extrapolation locale · zone partielle", Modifier.padding(6.dp), fontSize = 12.sp)
            }
        }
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
