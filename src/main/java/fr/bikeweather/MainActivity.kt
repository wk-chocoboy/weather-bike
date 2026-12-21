package fr.bikeweather

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

val Ink = Color(0xff191826)
val Purple = Color(0xff6041bc)
val Muted = Color(0xff606276)
val Lavender = Color(0xfff1eeff)
private val pill = RoundedCornerShape(28.dp)

class MainActivity : ComponentActivity() {
    private val weather by viewModels<WeatherModel>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Purple, surface = Color.White,
                background = Color.White, onSurface = Ink, onBackground = Ink)) {
                Surface(Modifier.fillMaxSize()) { App(weather) }
            }
        }
    }
}

@Composable
fun Caption(value: String, modifier: Modifier = Modifier) {
    Text(value, modifier, fontSize = 13.sp, lineHeight = 18.sp, color = Muted)
}

private enum class Tab(val title: String, val icon: Int) {
    TODAY("Aujourd’hui", R.drawable.bike), TRIP("Trajet", R.drawable.route),
    WEEK("Semaine", R.drawable.calendar), RADAR("Radar", R.drawable.rad)
}

/**
 * Racine Compose des quatre onglets. Le choix du départ dépend du lieu.
 * La reprise réactive le contrôle de fraîcheur. La pause arrête la localisation
 * et signale au radar de suspendre la lecture.
 */
@Composable
internal fun App(model: WeatherModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    val trip = tab == Tab.TRIP
    val radar = tab == Tab.RADAR
    var settings by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    var currentTime by remember { mutableLongStateOf(now()) }
    val place = model.place
    val forecast = model.forecast
    var chosen by rememberSaveable(place) { mutableLongStateOf(0) }
    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) model.locate() else model.message = "Localisation refusée. Recherche une ville."
    }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false; model.stopLocation() }
    }
    LaunchedEffect(resumed) {
        if (resumed) {
            if (!model.loading) model.load()
            while (true) {
                currentTime = now()
                delay((60 - currentTime % 60) * 1000)
                val age = now() - model.updated
                val hourChanged = model.forecast?.hours?.firstOrNull()?.let { now()-it.time >= 3600 } == true
                val expired = age > 21600 && model.forecast != null
                if (!model.loading && (hourChanged || expired || age >= 1800 && model.message.isEmpty())) {
                    model.load()
                }
            }
        }
    }
    if (settings) Settings(model.ride, { settings = false }, trip, model.trip.route?.metres) { model.settings(it); settings = false }
    if (search || place == null) {
        CitySearch(model.message, model.place != null, { search = false }, {
            search = false
            location.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }) { model.stopLocation(); chosen = 0; model.select(it); search = false }
        return
    }
    BackHandler(tab != Tab.TODAY) { tab = Tab.TODAY }
    Column(Modifier.fillMaxSize().safeDrawingPadding().widthIn(max = 600.dp).padding(horizontal = 16.dp)) {
        if (!trip) Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable { search = true }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.pin), "Changer de ville", Modifier.size(23.dp), tint = Purple)
                Column {
                    Text(place.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Caption(when {
                        radar -> "Carte des précipitations"
                        model.loading -> "Actualisation…"
                        forecast == null -> "Choisir un lieu"
                        else -> "Reçu le " + time(model.updated, forecast.zone, "dd/MM à HH:mm")
                    })
                }
            }
            if (!radar) IconButton(onClick = { model.load(true) }, enabled = !model.loading) {
                Text("↻", fontSize = 26.sp)
            }
            IconButton(onClick = { settings = true }) {
                Icon(painterResource(R.drawable.sliders), "Réglages du trajet", Modifier.size(23.dp))
            }
        }
        Box(Modifier.weight(1f)) {
            if (trip) TripScreen(model.trip, place, model.ride, currentTime, resumed) { settings = true }
            else if (radar) key(place) { Radar(place, forecast?.zone ?: ZoneId.systemDefault(), resumed, model) }
            else key(tab, place) {
                val scroll = rememberScrollState()
                Column(Modifier.fillMaxSize().verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (model.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (model.message.isNotEmpty()) Text(model.message, color = Color(0xff913709))
                    if (forecast != null) {
                        if (tab == Tab.WEEK) Week(forecast, model.air, model.airStatus)
                        else Today(forecast, chosen, model.ride, currentTime, model.air, model.airStatus,
                            scroll, { chosen = it }, { tab = Tab.RADAR })
                    } else if (!model.loading) {
                        Button(onClick = { model.load(true) }) { Text("Réessayer") }
                        TextButton(onClick = { search = true }) { Text("Changer de ville") }
                    }
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.padding(vertical = 7.dp)) {
            Tab.entries.forEach { item ->
                val selected = tab == item
                Button({
                    if (item == Tab.TRIP && selected) model.trip.page = TripPage.EDIT
                    tab = item
                }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("tab-${item.name}"),
                    contentPadding = PaddingValues(4.dp), colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) Ink else Color.White,
                        contentColor = if (selected) Color.White else Muted)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(painterResource(item.icon), null, Modifier.size(21.dp))
                        Text(item.title, fontSize = if (item == Tab.TODAY) 11.sp else 12.sp, lineHeight = 16.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

fun time(epoch: Long, zone: ZoneId, format: String = "HH:mm"): String =
    Instant.ofEpochSecond(epoch).atZone(zone).format(DateTimeFormatter.ofPattern(format))

internal fun Hour.icon(): Int = when {
    precipitation -> R.drawable.wet
    code == null || code >= 2 -> R.drawable.cloud
    daylight == true -> R.drawable.sun
    daylight == false -> R.drawable.moon
    else -> R.drawable.cloud
}

/**
 * Le repère suit les premiers et derniers créneaux, puis reste au centre. La seconde passe de dessin
 * ne change que le contraste dans le masque. Ses textes sont exclus de la lecture vocale.
 * La valeur 0 suit « Maintenant ». Les autres choix gardent leur instant Unix.
 */
@Composable
internal fun DeparturePicker(hours: List<Hour>, zone: ZoneId, pager: PagerState, choose: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager, hours) {
        snapshotFlow { pager.currentPage }.collect { index ->
            choose(if (index == 0) 0 else hours[index].time)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val layout = with(density) {
            DepartureLayout(constraints.maxWidth, hours.size, 58.dp.toPx() * fontScale.coerceAtLeast(1f))
        }
        val width = with(density) { layout.slot.toDp() }
        val gap = 2.dp
        // Lecture pendant le placement, sans recomposer les cellules à chaque pixel.
        val slide = Modifier.offset {
            IntOffset(layout.shift(pager.currentPage, pager.currentPageOffsetFraction), 0)
        }
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
            Box(slide.width(width).padding(horizontal = gap).fillMaxHeight().background(Ink, pill)
                .testTag("departureFocus"))
        }
        HorizontalPager(
            state = pager, modifier = Modifier.fillMaxWidth().testTag("departures"),
            pageSize = PageSize.Fixed(width), beyondViewportPageCount = layout.slots / 2,
            contentPadding = with(density) { PaddingValues(start = layout.start.toDp(), end = layout.end.toDp()) }
        ) { index ->
            val item = hours[index]
            val label = time(item.time, zone, "HH'h'mm")
            Box(slide.fillMaxWidth().padding(horizontal = gap)
                .semantics { selected = pager.currentPage == index }
                .clickable { scope.launch { pager.animateScrollToPage(index) } }) {
                DepartureHour(item, label, false, Modifier.fillMaxWidth())
                // Seule la partie du texte qui traverse le cadre devient claire.
                DepartureHour(item, label, true, Modifier.matchParentSize().clearAndSetSemantics {}
                    .drawWithCache {
                        val mask = Path().apply { addOutline(pill.createOutline(size, layoutDirection, this@drawWithCache)) }
                        val direction = if (layoutDirection == LayoutDirection.Ltr) 1 else -1
                        onDrawWithContent {
                            val offset = pager.layoutInfo.visiblePagesInfo.firstOrNull { it.index == index }?.offset
                                ?: return@onDrawWithContent
                            val left = -offset.toFloat() * direction
                            if (left > -size.width && left < size.width) {
                                translate(left) {
                                    clipPath(mask) {
                                        translate(-left) { this@onDrawWithContent.drawContent() }
                                    }
                                }
                            }
                        }
                    })
            }
        }
    }
}

@Composable
private fun DepartureHour(item: Hour, label: String, light: Boolean, modifier: Modifier) {
    val color = if (light) Color.White else Ink
    Column(modifier.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 12.sp, color = color)
        if (light) Spacer(Modifier.size(24.dp))
        else Image(painterResource(item.icon()), item.description, Modifier.size(24.dp))
        Text(item.temp?.let { "${it.roundToInt()}°" } ?: "—", fontWeight = FontWeight.Bold, color = color)
        Text(item.risk?.let { "$it %" } ?: "—", fontSize = 12.sp,
            color = if (light) Color(0xffb4d9ff) else Color(0xff28599f))
    }
}

/**
 * Résout l’heure choisie, avec repli sur la première si elle a expiré.
 * La durée du trajet agit sur la tenue. L’encart pluie reste celui du créneau sélectionné.
 */
@Composable
private fun Today(f: Forecast, chosen: Long, ride: Ride, currentTime: Long,
                  air: AirForecast?, airStatus: String, scroll: ScrollState,
                  choose: (Long) -> Unit, openRadar: () -> Unit) {
    val h = f.hours.find { it.time == chosen } ?: f.hours.first()
    val zone = f.zone
    val currentAir = air?.hours?.get(h.time)
    val scope = rememberCoroutineScope()
    val rainDetails = remember { BringIntoViewRequester() }
    var windOpen by rememberSaveable { mutableStateOf(false) }
    var airOpen by rememberSaveable { mutableStateOf(false) }
    val pager = key(f.hours.first().time) {
        rememberPagerState(initialPage = f.hours.indexOf(h)) { f.hours.size }
    }
    if (windOpen) WindDetail(f, h, { windOpen = false }) { index ->
        scope.launch { pager.scrollToPage(index) }
    }
    if (airOpen) AirDetail(f, h, air, airStatus, { airOpen = false }) { index ->
        scope.launch { pager.scrollToPage(index) }
    }
    val advice = remember(f, h, ride, currentTime) { f.outfit(h, ride, currentTime) }
    val image = when (h.icon()) {
        R.drawable.wet -> R.drawable.ride_wet
        R.drawable.cloud -> R.drawable.ride_cloud
        R.drawable.moon -> R.drawable.ride_cloud
        else -> R.drawable.ride_dry
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(h.icon()), null, Modifier.size(22.dp))
                Text(h.description, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            Text(h.temp?.let { "${it.roundToInt()}°C" } ?: "—", fontSize = 44.sp, lineHeight = 49.sp, fontWeight = FontWeight.Bold)
            Text("Ressenti météo " + (h.feels?.let { "${it.roundToInt()} °C" } ?: "—"),
                fontSize = 12.sp, lineHeight = 17.sp, color = Muted)
            Indicators(h, currentAir, openWind = { windOpen = true }, openRain = {
                scope.launch { rainDetails.bringIntoView() }
            }, openAir = { airOpen = true })
        }
        AnimatedRide(h, advice, image, Modifier.weight(1.08f).aspectRatio(1.21f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Départ", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(if (h == f.hours.first()) "Maintenant" else time(h.time, zone, "dd/MM · HH:mm z"), color = Purple)
    }
    key(f.hours.first().time) {
        DeparturePicker(f.hours, zone, pager, choose)
    }
    HorizontalDivider()
    Column {
        Text("Ma tenue à vélo", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Caption("${ride.speed} km/h · ${ride.effort.title} · ${ride.minutes} min")
    }
    if (advice == null) Text("Température manquante, tenue indisponible.")
    else Outfit(advice)
    Column(Modifier.bringIntoViewRequester(rainDetails), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RainCard(h, zone, openRadar)
        WindCard(h) { windOpen = true }
        AirCard(currentAir, airStatus) { airOpen = true }
    }
    Caption("Humidité ${h.humidity ?: "—"} %")
    Caption("Heures locales · ${zone.id}. Conseils indicatifs selon le vent, la pluie et l’effort.")
    TextButton(onClick = { scope.launch { scroll.animateScrollTo(0) } }) { Text("↑ Revenir au départ") }
    val uri = LocalUriHandler.current
    TextButton(onClick = { uri.openUri("https://open-meteo.com/en/licence") }) { Text("Météo adaptée d’Open-Meteo · CC BY 4.0") }
}

/**
 * Présente les groupes de [Advice] sans recalculer les seuils. Les illustrations résument
 * la couche extérieure, les jambes et les mains. Les autres pièces restent listées en texte.
 */
@Composable
internal fun Outfit(advice: Advice, trip: Boolean = false) {
    val worn = advice.wear
    val highlights = listOfNotNull(
        worn.lastOrNull { it in listOf(Gear.RAIN, Gear.SHELL, Gear.WINTER, Gear.LONG, Gear.LIGHT) },
        worn.firstOrNull { it in listOf(Gear.PANTS, Gear.TIGHTS, Gear.SHORTS) },
        worn.firstOrNull { it in listOf(Gear.WARM_GLOVES, Gear.GLOVES, Gear.THIN_GLOVES, Gear.RAIN_GLOVES) }
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(advice.comfort, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Purple)
        Caption(advice.air)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("À porter", fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth()) {
            highlights.forEach { piece ->
                val drawable = when (piece) {
                    Gear.RAIN -> R.drawable.coat_wet
                    Gear.SHELL, Gear.WINTER, Gear.LONG -> R.drawable.coat_dry
                    Gear.LIGHT -> R.drawable.shirt
                    Gear.PANTS, Gear.TIGHTS -> R.drawable.pants
                    Gear.SHORTS -> R.drawable.shorts
                    else -> R.drawable.gloves
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(drawable), null, Modifier.height(54.dp))
                    Text(piece.label, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        val (layers, extras) = (worn - highlights.toSet()).partition {
            it in listOf(Gear.THERMAL, Gear.BASE, Gear.WINTER, Gear.LONG, Gear.LIGHT)
        }
        if (layers.isNotEmpty()) {
            val prefix = if (Gear.SHELL in worn || Gear.RAIN in worn) "Sous la veste" else "Sous le maillot"
            Text("$prefix · " + layers.joinToString(" + ") { it.label }, fontSize = 14.sp)
        }
        if (extras.isNotEmpty()) Text(extras.joinToString(" · ") { it.label }, fontSize = 14.sp)
    }
    if (advice.pack.isNotEmpty() || advice.optional.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().background(Color(0xfff6f5fb), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)) {
            if (advice.pack.isNotEmpty()) {
                Text("À emporter", fontWeight = FontWeight.Bold, color = Purple, fontSize = 15.sp)
                Pieces(advice.pack)
                if (advice.optional.isNotEmpty()) HorizontalDivider(color = Color(0xffdedbe9))
            }
            if (advice.optional.isNotEmpty()) {
                var expanded by rememberSaveable(trip) { mutableStateOf(trip) }
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .clickable(onClickLabel = if (expanded) "Replier" else "Afficher") { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Facultatif", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Purple)
                    Text(" · ${advice.optional.size}", Modifier.weight(1f), color = Purple, fontSize = 14.sp)
                    Text(if (expanded) "−" else "+", color = Purple, fontSize = 22.sp)
                }
                if (expanded) Pieces(advice.optional)
            }
        }
    }
    Text(advice.reason, fontSize = 14.sp, lineHeight = 20.sp)
}

@Composable
private fun Pieces(pieces: List<Gear>) {
    Text(pieces.joinToString(" · ") { it.label }, Modifier.padding(vertical = 5.dp),
        fontSize = 14.sp, lineHeight = 20.sp)
}

/** Les changements restent locaux au dialogue jusqu’à la validation par « Appliquer ». */
@Composable
private fun Settings(ride: Ride, dismiss: () -> Unit, trip: Boolean, metres: Double?, save: (Ride) -> Unit) {
    var value by remember { mutableStateOf(ride) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Mon trajet") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Vitesse moyenne · ${value.speed} km/h")
            Slider(value.speed.toFloat(), { value = value.copy(speed = it.roundToInt()) },
                valueRange = 10f..35f, steps = 24)
            if (trip) {
                Caption(metres?.let { "Durée estimée · ${rideMinutes(it, value.speed)} min" }
                    ?: "La durée sera calculée à partir de la distance.")
                Caption("Vitesse, effort et sensibilité partagés avec Aujourd’hui.")
            } else {
                Text("Durée · ${value.minutes} min")
                Slider(value.minutes.toFloat(), { value = value.copy(minutes = (it / 15).roundToInt() * 15) },
                    valueRange = 15f..180f, steps = 10,
                    modifier = Modifier.semantics { contentDescription = "Durée du trajet" })
            }
            Text("Effort", fontWeight = FontWeight.SemiBold)
            Effort.entries.forEach { effort ->
                Row(Modifier.fillMaxWidth().clickable { value = value.copy(effort = effort) },
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(value.effort == effort, { value = value.copy(effort = effort) })
                    Text(effort.title)
                }
            }
            Caption("Sur un vélo électrique, estime ton effort avec assistance.")
            Text("Sensibilité au froid", Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
            Sensitivity.entries.forEach { option ->
                Row(Modifier.fillMaxWidth().clickable { value = value.copy(sensitivity = option) },
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(value.sensitivity == option, { value = value.copy(sensitivity = option) })
                    Text(option.title)
                }
            }
        }
    }, confirmButton = { Button({ save(value) }) { Text("Appliquer") } },
        dismissButton = { TextButton(dismiss) { Text("Annuler") } })
}

@Composable
private fun CitySearch(message: String, canClose: Boolean, close: () -> Unit,
                       locate: () -> Unit, choose: (Place) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Place>()) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    fun search() {
        if (busy || query.trim().length < 2) return
        val term = query
        busy = true
        feedback = ""
        results = emptyList()
        scope.launch {
            try {
                results = withContext(Dispatchers.IO) { cities(term) }
                if (results.isEmpty()) feedback = "Aucune ville trouvée."
            } catch (e: Exception) { feedback = networkError(e) }
            finally { busy = false }
        }
    }
    BackHandler(canClose) { close() }
    Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (canClose) TextButton(close) { Text("‹ Retour") }
        Image(painterResource(R.drawable.ride_dry), null, Modifier.fillMaxWidth().height(150.dp))
        Text("D’où pars-tu ?", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(query, { query = it; results = emptyList(); feedback = "" },
            Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, label = { Text("Ville") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }))
        Button(::search, Modifier.fillMaxWidth(), enabled = !busy && query.trim().length >= 2) {
            Text(if (busy) "Recherche…" else "Rechercher")
        }
        if (feedback.isNotBlank()) Text(feedback)
        results.forEach { city ->
            TextButton({ choose(city) }, Modifier.fillMaxWidth()) { Text(city.name) }
        }
        OutlinedButton(locate, Modifier.fillMaxWidth()) { Text("Utiliser ma position approximative") }
        if (message.isNotBlank()) Text(message)
        Caption("Le dernier lieu reste sur cet appareil. Open-Meteo reçoit la recherche et les coordonnées pour la météo. Ouvrir le radar transmet la zone visible aux fournisseurs de cartes. Aucun suivi en arrière-plan.")
        TextButton({ uri.openUri("https://www.geonames.org/") }) { Text("Villes · GeoNames via Open-Meteo") }
    }
}
