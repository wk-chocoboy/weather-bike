package fr.bikeweather

import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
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
import kotlinx.coroutines.flow.drop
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
            MaterialTheme(typography = MaterialTheme.typography.copy(
                titleLarge = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                titleMedium = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            ), colorScheme = lightColorScheme(primary = Purple, surface = Color.White,
                background = Color.White, onSurface = Ink, onBackground = Ink)) {
                Surface(Modifier.fillMaxSize()) { AvatarProvider { App(weather) } }
            }
        }
    }
}

@Composable
fun Caption(value: String, modifier: Modifier = Modifier) {
    Text(value, modifier, fontSize = 13.sp, lineHeight = 18.sp, color = Muted)
}

private enum class Tab(@StringRes val title: Int, val icon: Int) {
    TODAY(R.string.tab_today, R.drawable.bike),
    WHEN_RIDE(R.string.tab_when, R.drawable.story_clock),
    TRIP(R.string.tab_trip, R.drawable.route)
}

/**
 * Racine Compose des trois onglets. Le choix du départ dépend du lieu.
 * La reprise réactive le contrôle de fraîcheur. La pause arrête la localisation.
 */
@Composable
internal fun App(model: WeatherModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    val trip = tab == Tab.TRIP
    var settings by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    var minuteTick by remember { mutableLongStateOf(now()) }
    // Une réponse peut arriver après le dernier tick. Relire l’heure dès sa réception.
    val currentTime = remember(minuteTick, model.updated) { now() }
    val place = model.place
    val forecast = model.forecast
    var week by rememberSaveable(place) { mutableStateOf(true) }
    var scoreDay by rememberSaveable(place) { mutableStateOf<Long?>(null) }
    var chosen by rememberSaveable(place) { mutableStateOf<Long?>(null) }
    // Ne pas reporter un départ hors fenêtre sur les prochaines 24 h.
    val laterDay = remember(forecast, chosen) {
        forecast?.let { f ->
            val index = f.hours.indexOfFirst { it.time == chosen }
            if (index >= DepartureRules.horizon)
                Instant.ofEpochSecond(f.hours[index].time).atZone(f.zone).toLocalDate().toEpochDay()
            else null
        }
    }
    fun resetFilter() {
        scoreDay = null
        if (laterDay != null) chosen = 0L
    }
    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) model.locate() else model.message = labelText(R.string.error_location_denied)
    }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false; model.stopLocation() }
    }
    LaunchedEffect(resumed) {
        if (resumed) {
            if (!search && model.followDevice && !model.locating) model.refreshPosition()
            else if (!model.loading && !model.locating) model.load()
            while (true) {
                minuteTick = now()
                delay((60 - minuteTick % 60) * 1000)
                val age = now() - model.updated
                val hourChanged = model.forecast?.hours?.firstOrNull()?.let { now()-it.time >= 3600 } == true
                val expired = age > 21600 && model.forecast != null
                if (!model.locating && !model.loading && (!model.followDevice || model.message.isEmpty()) && (hourChanged || expired || age >= 1800 && model.message.isEmpty())) {
                    model.load()
                }
            }
        }
    }
    if (settings) Settings(model.ride, { settings = false }, trip, model.trip.route?.metres) { model.settings(it); settings = false }
    if (place == null && !search && (model.locating || model.followDevice && model.message.isEmpty())) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (search || place == null) {
        key(place) { CitySearch(model.message, model.place != null, model.followDevice, { search = false }, {
            model.forgetLocation()
            tab = Tab.TODAY
            search = false
        }, {
            search = false
            location.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }) { model.stopLocation(); chosen = null; model.select(it); search = false } }
        return
    }
    // Vérifier à nouveau au clic si le seuil de fraîcheur est passé entre deux ticks.
    fun canPlan(departure: Long): Boolean {
        val f = forecast ?: return false
        val index = if (departure == 0L) 0 else f.hours.indexOfFirst { it.time == departure }
        if (index < 0) return false
        val clock = now()
        val plan = DepartureRules.rank(f.hours, clock, model.updated, model.ride, model.air, index, 1)
        if (plan.stale) minuteTick = clock
        return plan.blockReason(0) == null
    }
    fun planAt(departure: Long) {
        if (!canPlan(departure)) return
        chosen = departure
        model.trip.begin(place,departure)
        tab = Tab.TRIP
    }
    BackHandler(tab != Tab.TODAY) {
        if (tab == Tab.WHEN_RIDE && scoreDay != null) {
            scoreDay = null
            week = true
        } else tab = Tab.TODAY
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().widthIn(max = 600.dp).padding(horizontal = 16.dp)) {
        if (!trip) Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable { search = true }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.pin), stringResource(R.string.location_change), Modifier.size(23.dp), tint = Purple)
                Column {
                    Text(place.name, style = MaterialTheme.typography.titleLarge, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Caption(when {
                        model.loading -> stringResource(R.string.today_refreshing)
                        forecast == null -> stringResource(R.string.location_choose)
                        else -> stringResource(R.string.today_received, time(model.updated, forecast.zone, "dd/MM"), time(model.updated, forecast.zone))
                    })
                }
            }
            IconButton(onClick = { model.load(true) }, enabled = !model.loading) {
                Text(stringResource(R.string.common_refresh), fontSize = 26.sp)
            }
            IconButton(onClick = { settings = true }) {
                Icon(painterResource(R.drawable.sliders), stringResource(R.string.common_settings), Modifier.size(23.dp))
            }
        }
        Box(Modifier.weight(1f)) {
            if (trip) TripScreen(model.trip, place, model.ride, currentTime, resumed, forecast?.zone) { settings = true }
            else key(tab, place, week, scoreDay) {
                val scroll = rememberScrollState()
                Column(Modifier.fillMaxSize().verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(if (tab == Tab.WHEN_RIDE && !week) 5.dp else 8.dp)) {
                    if (model.loading || model.locating) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (model.message.isNotEmpty()) Text(model.message, color = Color(0xff913709))
                    if (forecast != null) {
                        if (tab == Tab.WHEN_RIDE) {
                            RideTabs(week, scoreDay != null, model.ride, model::settings) { showWeek ->
                                week = showWeek
                                if (showWeek) scoreDay = null else resetFilter()
                            }
                            if (week) Week(forecast,model.air,model.airStatus,model.ride,currentTime,model.updated) { day ->
                                scoreDay = day
                                week = false
                            } else WhenRide(forecast,model.ride,currentTime,model.updated,model.air,
                                model.airStatus,scoreDay,chosen,{ chosen = it },::resetFilter,::planAt)
                        } else Today(forecast,chosen,model.ride,currentTime,model.updated,model.air,model.airStatus,
                            { chosen = it },::planAt)
                        ForecastCredits()
                    } else if (!model.loading && !model.locating) {
                        Button(enabled = !model.locating, onClick = { if (model.followDevice) model.refreshPosition() else model.load(true) }) { Text(stringResource(R.string.action_retry)) }
                        TextButton(onClick = { search = true }) { Text(stringResource(R.string.location_change)) }
                    }
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.padding(vertical = 7.dp)) {
            Tab.entries.forEach { item ->
                val selected = tab == item
                Button({
                    if (item == Tab.TRIP) {
                        if (model.trip.from == null && model.trip.to == null) {
                            val prefill = chosen?.takeUnless { tab == Tab.TODAY && laterDay != null }
                            model.trip.begin(place, prefill?.takeIf(::canPlan) ?: 0L)
                        } else if (selected) model.trip.page = TripPage.EDIT
                    }
                    week = item == Tab.WHEN_RIDE
                    scoreDay = null
                    tab = item
                }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("tab-${item.name}"),
                    contentPadding = PaddingValues(4.dp), colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) Ink else Color.White,
                        contentColor = if (selected) Color.White else Muted)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(painterResource(item.icon), null, Modifier.size(21.dp))
                        Text(stringResource(item.title), fontSize = 11.sp, lineHeight = 14.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
                    }
                }
            }
        }
    }
}

fun time(epoch: Long, zone: ZoneId, format: String = "HH:mm"): String =
    Instant.ofEpochSecond(epoch).atZone(zone).format(DateTimeFormatter.ofPattern(localPattern(format, uiLocale), uiLocale))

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
internal fun DeparturePicker(hours: List<Hour>, zone: ZoneId, pager: PagerState, plan: DeparturePlan? = null, choose: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager, hours) {
        // La première émission reflète l’affichage initial, pas une action de l’utilisateur.
        snapshotFlow { pager.currentPage }.drop(1).collect { index ->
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
        val foot = if (plan == null) 0.dp else 8.dp
        Box(Modifier.matchParentSize().padding(bottom = foot), contentAlignment = Alignment.Center) {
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
            val rating = plan?.let { it.ratings.getOrNull(index) ?: DepartureRating() }
            val grade = rating?.grade()
            val status = grade?.let { stringResource(rating.hazard?.label() ?: it.label) }
            val recommended = plan?.compatible?.contains(index) == true
            Column(slide.fillMaxWidth().padding(horizontal = gap)
                .testTag("departureHour-$index")
                .semantics {
                    selected = pager.currentPage == index
                    if (status != null) stateDescription = status
                }
                .clickable {
                    if (index == pager.currentPage) choose(if (index == 0) 0L else item.time)
                    else scope.launch { pager.animateScrollToPage(index) }
                }) {
              Box(Modifier.fillMaxWidth().background(
                  if (recommended && pager.currentPage != index) Color(0x192da05d) else Color.Transparent,pill)) {
                DepartureHour(item, label, rating, false, Modifier.fillMaxWidth())
                // Seule la partie du texte qui traverse le cadre devient claire.
                DepartureHour(item, label, rating, true, Modifier.matchParentSize().clearAndSetSemantics {}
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
              if (plan != null) Box(Modifier.fillMaxWidth().height(foot).padding(horizontal = 5.dp)
                  .padding(top = 4.dp).background(grade?.color ?: Color.Transparent,pill))
            }
        }
    }
}

@Composable
private fun DepartureHour(item: Hour, label: String, result: DepartureRating?, light: Boolean, modifier: Modifier) {
    val color = if (light) Color.White else Ink
    Column(modifier.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 12.sp, color = color)
        if (light) Spacer(Modifier.size(24.dp))
        else Image(painterResource(item.icon()), item.description, Modifier.size(24.dp))
        Text(item.temp?.let { stringResource(R.string.common_degree, it.roundToInt()) } ?: stringResource(R.string.common_missing), fontWeight = FontWeight.Bold, color = color)
        val value = when {
            result == null -> item.risk?.let { stringResource(R.string.common_percent, it) }
            result.hazard != null -> stringResource(R.string.slot_symbol)
            else -> result.displayScore()?.toString()
        }
        Text(value ?: stringResource(R.string.common_missing), fontSize = 12.sp,
            color = when {
                light -> Color(0xffb4d9ff)
                result?.hazard != null -> DepartureGrade.DANGER.color
                else -> Color(0xff28599f)
            })
    }
}

/**
 * Résout l’heure choisie, avec repli sur la première si elle a expiré.
 * La durée du trajet agit sur la tenue. L’encart pluie reste celui du créneau sélectionné.
 */
@Composable
private fun Today(full: Forecast, chosen: Long?, ride: Ride, currentTime: Long, updated: Long,
                  air: AirForecast?, airStatus: String,
                  choose: (Long) -> Unit, planAt: (Long) -> Unit) {
    val f = remember(full) { full.copy(hours = full.hours.take(DepartureRules.horizon)) }
    val plan = remember(full, ride, currentTime, updated, air) {
        DepartureRules.rank(full.hours,currentTime,updated,ride,air)
    }
    val index = f.hours.departureIndex(chosen)
    fun select(hour: Int) = choose(if (hour == 0) 0L else f.hours[hour].time)
    val h = f.hours[index]
    val zone = f.zone
    val currentAir = air?.hours?.get(h.time)
    var rainOpen by rememberSaveable { mutableStateOf(false) }
    var windOpen by rememberSaveable { mutableStateOf(false) }
    var airOpen by rememberSaveable { mutableStateOf(false) }
    val blocked = plan.blockReason(index)
    val startTrip = { if (blocked == null) planAt(if (index == 0) 0L else h.time) }
    val launch = startTrip.takeIf { blocked == null }
    if (windOpen || rainOpen) WeatherDetail(f, h, rainOpen, { windOpen = false; rainOpen = false }, launch, ::select)
    if (airOpen) AirDetail(f, h, air, airStatus, { airOpen = false }, launch, ::select)
    val advice = remember(full, h, ride, currentTime) { full.outfit(h, ride, currentTime) }
    RideWeather(h, advice, currentAir?.index, openWind = { windOpen = true }, openRain = {
        rainOpen = true
    }, openAir = { airOpen = true }, avatarLabel = R.string.today_avatar_link)
    DepartureChart(f, plan, index, air, ::select, extraGap = 6.dp)
    DepartureBanner(plan, zone, currentTime, index, ::select)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (advice != null) StoryButton(zone, f.hours, h, Modifier.weight(1.15f)) { slot, clock ->
            full.outfit(slot, ride, clock)?.let { slot.todayStory(it, zone, updated, clock, slot == f.hours.first()) }
        }
        Button(onClick = startTrip, enabled = blocked == null, modifier = Modifier.testTag("todayChoose").weight(1f).heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = Purple),
            contentPadding = PaddingValues(4.dp)) {
            Icon(painterResource(R.drawable.route), null, Modifier.size(17.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(blocked ?: R.string.plan_short), fontSize = 13.sp)
        }
    }
    HorizontalDivider()
    if (advice == null) Text(stringResource(R.string.error_no_outfit)) else Outfit(advice)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RainCard(h, zone) { rainOpen = true }
        WindCard(h) { windOpen = true }
        AirCard(currentAir, airStatus) { airOpen = true }
    }

}

@Composable
internal fun RideWeather(h: Hour, advice: Advice?, aqi: Int?, openWind: (() -> Unit)? = null,
                         openRain: (() -> Unit)? = null, openAir: (() -> Unit)? = null,
                         @StringRes avatarLabel: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(h.icon()), null, Modifier.size(22.dp))
                Text(h.description, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            Text(h.temp?.let { stringResource(R.string.common_celsius_short, it.roundToInt()) } ?: stringResource(R.string.common_missing), fontSize = 38.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.today_feels_like, h.feels?.let { stringResource(R.string.common_celsius, it.roundToInt()) } ?: stringResource(R.string.common_missing)),
                fontSize = 12.sp, lineHeight = 17.sp, color = Muted)
            Indicators(h, aqi, openWind, openRain, openAir)
        }
        AvatarButton(Modifier.weight(1.08f), advice?.let { h.scene(it.wear) }, labelRes = avatarLabel) {
            AnimatedRide(h, advice, Modifier.fillMaxWidth().aspectRatio(1.21f))
        }
    }
}

@Composable
internal fun SectionLabel(label: String) {
    Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp)
}

internal fun Advice.highlights() = listOfNotNull(
        wear.lastOrNull { it in listOf(Gear.RAIN, Gear.SHELL, Gear.WINTER, Gear.LONG, Gear.LIGHT) },
        wear.firstOrNull { it in listOf(Gear.PANTS, Gear.TIGHTS, Gear.SHORTS) },
        wear.firstOrNull { it in listOf(Gear.WARM_GLOVES, Gear.GLOVES, Gear.THIN_GLOVES, Gear.RAIN_GLOVES) }
    )

internal fun Gear.illustration() = when (this) {
    Gear.RAIN -> R.drawable.coat_wet
    Gear.SHELL, Gear.WINTER, Gear.LONG -> R.drawable.coat_dry
    Gear.LIGHT -> R.drawable.shirt
    Gear.PANTS, Gear.TIGHTS -> R.drawable.pants
    Gear.SHORTS -> R.drawable.shorts
    else -> R.drawable.gloves
}

/**
 * Présente les groupes de [Advice] sans recalculer les seuils. Les illustrations résument
 * la couche extérieure, les jambes et les mains. Les pièces à emporter et les options restent listées séparément.
 */
@Composable
internal fun Outfit(advice: Advice) {
    val worn = advice.wear
    val highlights = advice.highlights()
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(advice.comfort, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Purple)
        Caption(advice.air)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.today_wear))
        Row(Modifier.fillMaxWidth()) {
            highlights.forEach { piece ->
                val drawable = piece.illustration()
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(drawable), null, Modifier.height(46.dp))
                    Text(piece.label, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
    Text(advice.reason, fontSize = 14.sp, lineHeight = 20.sp)
    if (advice.pack.isNotEmpty() || advice.optional.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().background(Color(0xfff6f5fb), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)) {
            if (advice.pack.isNotEmpty()) {
                Text(stringResource(R.string.today_pack), fontWeight = FontWeight.Bold, color = Purple, fontSize = 15.sp)
                Pieces(advice.pack)
                if (advice.optional.isNotEmpty()) HorizontalDivider(color = Color(0xffdedbe9))
            }
            if (advice.optional.isNotEmpty()) {
                var expanded by rememberSaveable { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .clickable(onClickLabel = if (expanded) stringResource(R.string.action_collapse) else stringResource(R.string.action_show)) { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.today_optional), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Purple)
                    Text(stringResource(R.string.today_optional_count, advice.optional.size), Modifier.weight(1f), color = Purple, fontSize = 14.sp)
                    Text(if (expanded) stringResource(R.string.common_minus) else stringResource(R.string.common_plus), color = Purple, fontSize = 22.sp)
                }
                if (expanded) Pieces(advice.optional)
            }
        }
    }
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
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.common_my_trip), style = MaterialTheme.typography.titleLarge) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.settings_speed, value.speed))
            Slider(value.speed.toFloat(), { value = value.copy(speed = it.roundToInt()) },
                valueRange = 10f..35f, steps = 24)
            if (trip) {
                Caption(metres?.let { stringResource(R.string.settings_estimate, rideMinutes(it, value.speed)) }
                    ?: stringResource(R.string.settings_distance_hint))
                Caption(stringResource(R.string.settings_shared))
            } else {
                Text(stringResource(R.string.settings_duration, value.minutes))
                Slider(value.minutes.toFloat(), { value = value.copy(minutes = (it / 15).roundToInt() * 15) },
                    valueRange = 15f..180f, steps = 10,
                    modifier = Modifier.semantics { contentDescription = labelText(R.string.settings_duration_label) })
            }
            Text(stringResource(R.string.settings_effort), fontWeight = FontWeight.SemiBold)
            Effort.entries.forEach { effort ->
                Row(Modifier.fillMaxWidth().clickable { value = value.copy(effort = effort) },
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(value.effort == effort, { value = value.copy(effort = effort) })
                    Text(effort.title)
                }
            }
            Caption(stringResource(R.string.settings_assistance))
            Text(stringResource(R.string.settings_sensitivity), Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
            Sensitivity.entries.forEach { option ->
                Row(Modifier.fillMaxWidth().clickable { value = value.copy(sensitivity = option) },
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(value.sensitivity == option, { value = value.copy(sensitivity = option) })
                    Text(option.title)
                }
            }
            PublicLinks()
            AppCheckDiagnostic()
        }
    }, confirmButton = { Button({ save(value) }) { Text(stringResource(R.string.action_apply)) } },
        dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable
private fun CitySearch(message: String, canClose: Boolean, followDevice: Boolean, close: () -> Unit, forget: () -> Unit,
                       locate: () -> Unit, choose: (Place) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Place>()) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun search() {
        if (busy || query.trim().length < 2) return
        val term = query
        busy = true
        feedback = ""
        results = emptyList()
        scope.launch {
            try {
                results = withContext(Dispatchers.IO) { cities(term) }
                if (results.isEmpty()) feedback = labelText(R.string.error_city_empty)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { feedback = networkError(e) }
            finally { busy = false }
        }
    }
    BackHandler(canClose) { close() }
    Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (canClose || followDevice) {
            var confirm by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (canClose) TextButton(close) { Text(stringResource(R.string.action_back)) }
                TextButton({ confirm = true }) { Text(stringResource(R.string.location_forget)) }
            }
            if (confirm) AlertDialog(onDismissRequest = { confirm = false },
                text = { Text(stringResource(R.string.location_forget_info)) },
                confirmButton = { TextButton({ confirm = false; query = ""; results = emptyList(); forget() }) {
                    Text(stringResource(R.string.location_forget))
                } },
                dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.action_cancel)) } })
        }
        AvatarRide(demoScene,Modifier.fillMaxWidth().height(150.dp))
        Text(stringResource(R.string.location_origin), style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(query, { query = it; results = emptyList(); feedback = "" },
            Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, label = { Text(stringResource(R.string.location_city)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }))
        Button(::search, Modifier.fillMaxWidth(), enabled = !busy && query.trim().length >= 2) {
            Text(if (busy) stringResource(R.string.action_searching) else stringResource(R.string.action_search))
        }
        if (feedback.isNotBlank()) Text(feedback)
        results.forEach { city ->
            TextButton({ choose(city) }, Modifier.fillMaxWidth()) { Text(city.name) }
        }
        OutlinedButton(locate, Modifier.fillMaxWidth()) { Text(stringResource(R.string.location_use)) }
        if (message.isNotBlank()) Text(message)
        Caption(stringResource(R.string.today_privacy))
        PublicLinks(privacyOnly = true)
        Credit(R.string.credit_cities, "https://www.geonames.org/")
    }
}

@Composable
private fun PublicLinks(privacyOnly: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val french = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "fr"
    val home = "https://bike-weather.pages.dev/"
    val links = listOf(
        stringResource(R.string.web_privacy) to if (french) "confidentialite/" else "privacy/",
        stringResource(R.string.web_delete) to if (french) "suppression/" else "delete-data/",
        stringResource(R.string.web_home) to if (french) "" else "?lang=en"
    )
    @Composable
    fun Link(index: Int) {
        val (label, path) = links[index]
        val url = home + path
        MenuLink(onClick = {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, url.toUri())
            try {
                context.startActivity(intent)
            } catch (_: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(context, url, android.widget.Toast.LENGTH_LONG).show()
            } catch (_: SecurityException) {
                android.widget.Toast.makeText(context, url, android.widget.Toast.LENGTH_LONG).show()
            }
        }) {
            val short = when (index) {
                1 -> stringResource(R.string.menu_data)
                2 -> stringResource(R.string.menu_site)
                else -> label
            }
            Text(short, Modifier.clearAndSetSemantics { contentDescription = label },
                maxLines = 1, softWrap = false, fontSize = 11.sp)
        }
    }
    if (privacyOnly) Link(0) else {
        HorizontalDivider(Modifier.padding(top = 6.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Link(0)
                Link(2)
                Link(1)
            }
        }
    }
}

@Composable
internal fun Credit(id: Int, url: String? = null) {
    val uri = LocalUriHandler.current
    Text(stringResource(id), if (url == null) Modifier else Modifier.clickable { uri.openUri(url) }.padding(vertical = 5.dp),
        color = Muted, fontSize = 8.sp, lineHeight = 11.sp,
        textDecoration = if (url == null) null else androidx.compose.ui.text.style.TextDecoration.Underline)
}

@Composable
private fun ForecastCredits() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Credit(R.string.credit_weather, "https://open-meteo.com/en/licence")
        Credit(R.string.weather_air_source)
    }
}

@Composable
internal fun MenuLink(enabled: Boolean = true, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
        .heightIn(min = 36.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) Purple else Muted) {
            ProvideTextStyle(MaterialTheme.typography.labelMedium) { content() }
        }
    }
}
