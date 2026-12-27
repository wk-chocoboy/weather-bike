package fr.bikeweather

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.*
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.*
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

internal val tileClient by lazy {
    okhttp3.OkHttpClient.Builder().followRedirects(false).addInterceptor { chain ->
        val request = chain.request().newBuilder()
            .header("User-Agent", "BikeWeather/0.1 (Android fr.bikeweather)").build()
        countTile(request.url.host)
        chain.proceed(request)
    }.build()
}

private fun Place.geoPoint() = Point.fromLngLat(lon, lat)

private fun tripStyle(route: CycleRoute): Style.Builder {
    val streets = TileSet("2.2.0", "https://tile.openstreetmap.org/{z}/{x}/{y}.png")
    val style = Style.Builder().fromJson("""{"version":8,"sources":{},"layers":[]}""")
        .withSource(RasterSource("osm", streets, 256))
        .withLayer(RasterLayer("streets", "osm").withProperties(rasterSaturation(-0.65f)))
        .withSource(GeoJsonSource("path", LineString.fromLngLats(route.line.map { it.geoPoint() })))
    fun stroke(id: String, color: String, width: Float) {
        style.withLayer(LineLayer(id, "path").withProperties(lineColor(color), lineWidth(width),
            lineJoin(Property.LINE_JOIN_ROUND), lineCap(Property.LINE_CAP_ROUND)))
    }
    stroke("outline", "#ffffff", 8f)
    stroke("bike", "#6041bc", 4.5f)
    route.points.forEachIndexed { index, place ->
        val id = "stop$index"
        val mid = index == 1
        val color = listOf("#6041bc", "#ffffff", "#08796d")[index]
        style.withSource(GeoJsonSource(id, place.geoPoint()))
            .withLayer(CircleLayer(id, id).withProperties(circleRadius(if (mid) 4f else 8f),
                circleColor(color), circleStrokeWidth(2.5f), circleStrokeColor(if (mid) "#6041bc" else "#ffffff")))
    }
    return style
}

// La carte peut quitter la composition avant son activité, ou être détruite avec elle.
internal fun Lifecycle.bindTripMap(send: (Lifecycle.Event) -> Unit): () -> Unit {
    var destroyed = false
    val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_DESTROY) destroyed = true
        if (event != Lifecycle.Event.ON_CREATE) send(event)
    }
    addObserver(observer)
    return {
        removeObserver(observer)
        if (!destroyed) {
            destroyed = true
            if (currentState.isAtLeast(Lifecycle.State.RESUMED)) send(Lifecycle.Event.ON_PAUSE)
            if (currentState.isAtLeast(Lifecycle.State.STARTED)) send(Lifecycle.Event.ON_STOP)
            send(Lifecycle.Event.ON_DESTROY)
        }
    }
}

/** La carte garde son zoom quand l’heure ou le profil change. Un nouveau tracé recrée la vue. */
@Composable
internal fun TripMap(route: CycleRoute) = key(route, LocalLifecycleOwner.current) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    val pad = with(LocalDensity.current) { 30.dp.roundToPx() }
    val fit = remember {
        val bounds = LatLngBounds.Builder().includes(route.line.map { LatLng(it.lat, it.lon) }).build()
        CameraUpdateFactory.newLatLngBounds(bounds, pad, pad, 2 * pad, pad)
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    val view = remember {
        MapLibre.getInstance(context.applicationContext)
        HttpRequestUtil.setOkHttpClient(tileClient)
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true).setPrefetchZoomDelta(0)
        MapView(context, options).apply { onCreate(null) }
    }
    DisposableEffect(view) {
        var alive = true
        // addObserver rejoue les transitions déjà franchies par l’activité.
        val dispose = lifecycle.bindTripMap { event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                Lifecycle.Event.ON_DESTROY -> {
                    alive = false
                    map = null
                    view.onDestroy()
                }
                else -> Unit
            }
        }
        view.getMapAsync { m ->
            if (!alive) return@getMapAsync
            map = m
            m.setMaxZoomPreference(18.0)
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            view.doOnLayout {
                if (alive) {
                    m.moveCamera(fit)
                    m.setStyle(tripStyle(route))
                }
            }
        }
        onDispose { dispose() }
    }
    Box(Modifier.fillMaxWidth().height(192.dp).clip(RoundedCornerShape(18.dp)).background(Lavender)) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        Surface(Modifier.align(Alignment.TopEnd).padding(7.dp), color = Color.White,
            shape = RoundedCornerShape(18.dp), shadowElevation = 2.dp) {
            Column {
                for (delta in listOf(1.0, -1.0)) {
                    val label = if (delta > 0) stringResource(R.string.action_zoom_in) else stringResource(R.string.action_zoom_out)
                    IconButton({ map?.easeCamera(CameraUpdateFactory.zoomBy(delta), 300) },
                        Modifier.size(42.dp).semantics { contentDescription = label }) {
                        Text(if (delta > 0) stringResource(R.string.common_plus) else stringResource(R.string.common_minus), fontSize = 23.sp)
                    }
                }
                IconButton({ map?.easeCamera(fit, 350) }, Modifier.size(42.dp)) {
                    Icon(painterResource(R.drawable.pin), stringResource(R.string.action_recenter), Modifier.size(19.dp), tint = Purple)
                }
            }
        }
    }
}
