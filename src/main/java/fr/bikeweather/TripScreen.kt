package fr.bikeweather

import androidx.compose.ui.platform.testTag

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import java.time.Instant
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

private val sea = Color(0xff08796d)
private val panel = RoundedCornerShape(18.dp)
private val steps = listOf(labelText(R.string.common_departure), labelText(R.string.common_middle), labelText(R.string.common_arrival))
private fun Hour?.degrees() = this?.temp?.let { labelText(R.string.common_degree, it.roundToInt()) } ?: labelText(R.string.common_missing)
private fun Hour?.rainLabel() = this?.risk?.let { labelText(R.string.common_percent, it) } ?: labelText(R.string.common_missing)
private fun elapsed(minutes: Int) = if (minutes < 60) labelText(R.string.common_minutes, minutes)
    else labelText(R.string.trip_duration).format(minutes / 60, minutes % 60)

@Composable
internal fun TripScreen(model: TripModel, current: Place, profile: Ride, stamp: Long,
                        resumed: Boolean, originZone: ZoneId?, settings: () -> Unit) {
    var start by remember { mutableStateOf<Boolean?>(null) }
    start?.let { AddressDialog(model, it, current) { start = null } }
    LaunchedEffect(stamp, resumed) { if (resumed) model.refresh(now()) }
    val path = model.route
    val forecasts = model.forecasts
    val zone = forecasts.firstOrNull()?.zone ?: originZone ?: ZoneId.systemDefault()
    val options = remember(stamp,zone) { tripTimes(stamp,zone) }
    val departure = maxOf(stamp,model.departure)
    val hours = remember(forecasts, stamp, options.last()) {
        forecasts.firstOrNull()?.hours.orEmpty().filter { it.time + 3600 > stamp && it.time <= options.last() }
    }
    val selected = remember(hours, departure) { hours.find { departure - it.time in 0..3599 } }
    val storyHours = remember(hours, departure, zone) { hours.onLocalDay(departure, zone) }
    val plan = remember(path, forecasts, departure, profile, model.air, selected, uiLocale) {
        if (path != null && selected != null) planTrip(path, forecasts, departure, profile, model.air) else null
    }
    val page = if (plan == null) TripPage.EDIT else model.page
    fun back() {
        model.page = TripPage.EDIT
    }
    BackHandler(page != TripPage.EDIT) { back() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
            if (page == TripPage.EDIT) {
                Icon(painterResource(R.drawable.route), null, Modifier.size(23.dp), tint = Purple)
                Spacer(Modifier.width(9.dp))
            } else IconButton(::back, Modifier.semantics { contentDescription = labelText(R.string.action_return) }) {
                Text(stringResource(R.string.common_arrow_back), fontSize = 23.sp)
            }
            Text(page.label, Modifier.weight(1f), style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
            if (page == TripPage.EDIT) AvatarButton(scene = plan?.advice?.let { plan.stops.first().hour?.scene(it.wear) })
            IconButton(settings) {
                Icon(painterResource(R.drawable.sliders), stringResource(R.string.common_settings), Modifier.size(22.dp))
            }
        }
        key(page) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (page == TripPage.EDIT) {
                    TripPlaces(model) { start = it }
                    TripSchedule(options,departure,zone) { model.departure = it }
                    if (path == null && model.from != null && model.to != null && model.pending.isBlank() && model.error.isBlank()) {
                        TripButton(stringResource(R.string.trip_compute),model::calculate)
                    }
                    if (path != null && selected == null && forecasts.isNotEmpty())
                        Caption(stringResource(R.string.trip_unavailable_time))
                    if (path != null) {
                        TripMap(path)
                        TripStats(path, profile, plan, zone)
                    } else if (model.pending.isBlank() && model.error.isBlank()) {
                        Caption(stringResource(R.string.trip_choose_places))
                    }
                    if (model.pending.isNotBlank()) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Caption(model.pending)
                    }
                    if (model.error.isNotBlank()) {
                        Text(model.error, color = MaterialTheme.colorScheme.error)
                        if (path != null || model.from != model.to) {
                            OutlinedButton({
                                if (path == null) model.calculate() else model.refresh(now(), true)
                            }) { Text(if (path == null) stringResource(R.string.action_retry) else stringResource(R.string.trip_reload)) }
                        }
                    }
                    ProfileRow(profile, settings)
                    if (plan != null && selected != null) {
                        TripButton(stringResource(R.string.trip_conditions_action)) {
                            model.selected = 0
                            model.page = TripPage.WEATHER
                        }
                        Caption(stringResource(R.string.trip_estimate, zone.id))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (model.from != current || model.to != null) TextButton({ model.clear(current) }) { Text(stringResource(R.string.trip_clear)) }
                    }
                    Credits()
                } else if (plan != null) {
                    val first = model.from?.name.orEmpty().substringBefore(',')
                    val last = model.to?.name.orEmpty().substringBefore(',')
                    Text(stringResource(R.string.trip_route, first, last), fontWeight = FontWeight.Bold, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                    val route = requireNotNull(path)
                    Caption(stringResource(R.string.trip_summary, route.distanceLabel(), elapsed(plan.ride.minutes), profile.speed, profile.effort.title))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(time(departure,zone,"dd MMM · HH:mm"),fontSize=13.sp,fontWeight=FontWeight.Bold)
                            Caption(zone.id)
                        }
                    }
                    TripConditions(plan, zone, model.selected) { model.selected = it }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        TripAction(R.string.short_edit,R.string.trip_edit,"editTrip",::back)
                        TripAction(R.string.short_new,R.string.new_trip,"newTrip") {
                            model.begin(current,model.departure.takeIf { it > stamp } ?: 0L)
                        }
                        if (plan.advice != null) StoryButton(zone, storyHours, requireNotNull(selected), Modifier.weight(1.15f), compact = true) { slot, clock ->
                            val next = if (slot == selected) plan else
                                planTrip(route, forecasts, maxOf(clock, slot.time), profile, model.air)
                            next.takeIf { it.advice != null && it.stops.first().hour != null }
                                ?.story(zone, model.updated, clock, route.metres)
                        }
                    }
                    HorizontalDivider()
                    if (plan.advice != null) Outfit(plan.advice) else Text(stringResource(R.string.error_trip_temperature))
                    TripSummary(plan, zone, model.loadingAir)
                    Caption(stringResource(R.string.trip_forecast_hint, zone.id))
                    Credits()

                }
            }
        }
    }
}

@Composable
private fun TripButton(label: String, action: () -> Unit) {
    Button(action, Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Ink)) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProfileRow(profile: Ride, settings: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = settings).heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.sliders), null, Modifier.size(17.dp), tint = Purple)
        Text(stringResource(R.string.trip_profile, profile.speed, profile.effort.title, profile.sensitivity.title),
            Modifier.weight(1f), color = Purple, fontSize = 13.sp)
        Text(stringResource(R.string.common_chevron), color = Purple, fontSize = 22.sp)
    }
}

@Composable
private fun TripPlaces(model: TripModel, pick: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color(0xfff6f5fb), panel).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            listOf(model.from, model.to).forEachIndexed { index, place ->
                if (index == 1) HorizontalDivider()
                Row(Modifier.fillMaxWidth().clickable { pick(index == 0) }.padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).border(3.dp, if (index == 0) Purple else sea, CircleShape))
                    Column(Modifier.padding(horizontal = 10.dp)) {
                        Caption(if (index == 0) stringResource(R.string.common_departure) else stringResource(R.string.common_arrival))
                        Text(place?.name ?: stringResource(R.string.location_choose), fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        IconButton(model::swap, Modifier.background(Color.White, CircleShape)
            .semantics { contentDescription = labelText(R.string.trip_swap) }, enabled = model.from != null || model.to != null) {
            Text(stringResource(R.string.trip_swap_symbol), color = Purple, fontSize = 23.sp)
        }
    }
}

@Composable
private fun TripStats(path: CycleRoute, ride: Ride, plan: TripPlan?, zone: ZoneId) {
    val end = plan?.stops?.last()?.instant
    val day = if (plan != null && end != null && time(plan.stops.first().instant, zone, "dd/MM") != time(end, zone, "dd/MM"))
        time(end, zone, "dd/MM") else stringResource(R.string.common_arrival)
    val km = path.distanceLabel()
    val values = listOf(km, elapsed(rideMinutes(path.metres, ride.speed)), end?.let { time(it, zone) } ?: stringResource(R.string.common_missing))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        values.forEachIndexed { index, text ->
            if (index != 0) VerticalDivider(Modifier.height(36.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (index == 1) Purple else Ink)
                Caption(listOf(stringResource(R.string.trip_distance), stringResource(R.string.trip_duration_estimate), day)[index])
            }
        }
    }
}

private fun CycleRoute.distanceLabel() = if (metres < 1000) labelText(R.string.common_metres, metres.roundToInt())
    else String.format(uiLocale, labelText(R.string.trip_kilometres), metres / 1000)

@Composable
private fun TripConditions(plan: TripPlan, zone: ZoneId, selected: Int, select: (Int) -> Unit) {
    val day = time(plan.stops.first().instant, zone, "dd/MM")
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        plan.stops.forEachIndexed { index, stop ->
            val active = selected == index
            val date = time(stop.instant, zone, "dd/MM")
            Column(Modifier.weight(1f).fillMaxHeight().clip(panel)
                .background(if (active) Lavender else Color(0xfff6f5fb))
                .then(if (active) Modifier.border(1.dp, Purple, panel) else Modifier)
                .semantics { this.selected = active }
                .clickable { select(index) }.padding(vertical = 8.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(steps[index], fontSize = 12.sp, lineHeight = 16.sp, color = if (active) Purple else Muted)
                if (date != day) Caption(date)
                Text(time(stop.instant, zone), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.common_pair, stop.hour.degrees(), stop.hour.rainLabel()), fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
    val stop = plan.stops[selected]
    if (stop.hour == null) Caption(stringResource(R.string.error_stop_weather))
    else RideWeather(stop.hour, plan.advice, stop.aqi, avatarLabel = R.string.trip_avatar_link)
}

@Composable
private fun Credits() {
    val uri = LocalUriHandler.current
    Caption(stringResource(R.string.credit_trip))
    Row {
        TextButton({ uri.openUri("https://www.openstreetmap.org/copyright") }) { Text(stringResource(R.string.credit_map)) }
        TextButton({ uri.openUri("https://open-meteo.com/en/licence") }) { Text(stringResource(R.string.credit_meteo)) }
    }
}

@Composable
private fun TripSummary(plan: TripPlan, zone: ZoneId, loadingAir: Boolean) {
    SectionLabel(stringResource(R.string.trip_on_route))
    Caption(stringResource(R.string.trip_max))
    val wet = plan.stops.indexOfFirst { it.hour?.let { h -> h.precipitation || (h.risk ?: 0) >= 30 } == true }
    val rain = when {
        wet >= 0 -> stringResource(R.string.common_pair, steps[wet], time(plan.stops[wet].instant, zone))
        plan.stops.any { it.hour?.risk == null } -> stringResource(R.string.trip_partial)
        else -> stringResource(R.string.trip_low_risk)
    }
    TripMetric(stringResource(R.string.weather_rain_card, plan.rain?.let { labelText(R.string.common_percent, it) } ?: labelText(R.string.common_missing)), rain, R.drawable.rain_landscape, plan, zone) {
        it.hour.rainLabel()
    }
    TripMetric(stringResource(R.string.weather_wind_card, plan.wind ?: labelText(R.string.common_missing)), stringResource(R.string.trip_gusts, plan.gust ?: labelText(R.string.common_missing)),
        R.drawable.wind_landscape, plan, zone) {
        labelText(R.string.trip_wind_gusts, it.hour?.wind ?: labelText(R.string.common_missing), it.hour?.gust ?: labelText(R.string.common_missing))
    }
    val air = when {
        loadingAir -> stringResource(R.string.trip_loading)
        plan.aqi == null -> stringResource(R.string.trip_air_missing)
        else -> airStyle(plan.aqi).label
    }
    TripMetric(stringResource(R.string.weather_air_card, plan.aqi ?: labelText(R.string.common_missing)), air, R.drawable.air_landscape, plan, zone) { stop ->
        stop.aqi?.let { labelText(R.string.common_pair, it, airStyle(it).label) } ?: labelText(R.string.common_missing)
    }
    if (plan.partial && !loadingAir) Caption(stringResource(R.string.trip_incomplete))
}

@Composable
private fun TripMetric(title: String, subtitle: String, image: Int, plan: TripPlan, zone: ZoneId,
                       detail: (Passage) -> String) {
    var open by remember { mutableStateOf(false) }
    Column {
        WeatherCard(title, if (open) labelText(R.string.action_collapse) else labelText(R.string.trip_detail), image, { open = !open }) {
            Caption(subtitle)
        }
        if (open) plan.stops.forEachIndexed { i, stop ->
            Caption(stringResource(R.string.trip_step_detail, steps[i], time(stop.instant, zone), detail(stop)), Modifier.padding(vertical = 5.dp))
        }
    }
}

// Instants réels pour conserver les deux occurrences d'une heure au changement d'heure.
internal fun tripTimes(stamp: Long, zone: ZoneId): List<Long> {
    val now = Instant.ofEpochSecond(stamp).atZone(zone)
    val end = now.toLocalDate().plusDays(7).atStartOfDay(zone).toEpochSecond()
    val first = now.withMinute(0).withSecond(0).withNano(0).toEpochSecond()
    return (first until end step 3600L).toList()
}

@Composable
private fun TripSchedule(options: List<Long>, departure: Long, zone: ZoneId, set: (Long) -> Unit) {
    fun local(at: Long) = Instant.ofEpochSecond(at).atZone(zone)
    val days = remember(options,zone) { options.groupBy { local(it).toLocalDate() } }
    val chosen = local(departure)
    val current = chosen.toLocalDate()
    val times = days[current].orEmpty()
    val selected = times.firstOrNull { departure-it in 0..3599 }
    fun hour(at: Long): String {
        if (at == options.first()) return labelText(R.string.common_now)
        val ambiguous = zone.rules.getValidOffsets(local(at).toLocalDateTime()).size > 1
        return time(at,zone,if (ambiguous) "HH:mm xxx" else "HH:mm")
    }
    Row(Modifier.fillMaxWidth().testTag("tripPlannedTime"),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        TimeMenu(Modifier.weight(1.12f),stringResource(R.string.week_day),time(departure,zone,"EEE d MMM"),
            time(departure,zone,"dd/MM"), days.keys.map { it.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM",uiLocale)) }) { index ->
            val candidates = days.values.elementAt(index)
            val next = candidates.firstOrNull { local(it).hour == chosen.hour } ?: candidates.first()
            set(if (next == options.first()) 0L else next)
        }
        TimeMenu(Modifier.weight(1f),stringResource(R.string.weather_hour),
            selected?.let(::hour) ?: time(departure,zone), time(departure,zone), times.map(::hour)) { index ->
            set(if (times[index] == options.first()) 0L else times[index])
        }
    }
}

@Composable
private fun TimeMenu(modifier: Modifier, title: String, value: String, compact: String, choices: List<String>, pick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(Modifier.fillMaxWidth().clip(panel).background(Color(0xfff6f5fb)).clickable { open = true }
            .heightIn(min=48.dp).padding(horizontal=7.dp), verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(2.dp)) {
            Caption(title)
            Spacer(Modifier.width(6.dp))
            val style = LocalTextStyle.current.copy(fontSize = 14.sp, lineHeight = 18.sp,
                color = Ink, fontWeight = FontWeight.SemiBold)
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            BoxWithConstraints(Modifier.weight(1f)) {
                val fits = measurer.measure(value, style, softWrap = false).size.width <= constraints.maxWidth
                Text(if (fits) value else compact, style = style, maxLines = 1,
                    modifier = Modifier.semantics { contentDescription = value })
            }
            Text("▾",color=Purple)
        }
        DropdownMenu(expanded=open,onDismissRequest={ open=false },modifier=Modifier.heightIn(max=340.dp)) {
            choices.forEachIndexed { index, label ->
                DropdownMenuItem(text={ Text(label) },onClick={ open=false; pick(index) })
            }
        }
    }
}

@Composable
private fun RowScope.TripAction(short: Int, long: Int, tag: String, action: () -> Unit) {
    val description = stringResource(long)
    TextButton(onClick=action,modifier=Modifier.weight(1f).heightIn(min=48.dp).testTag(tag).semantics { contentDescription=description },
        colors=ButtonDefaults.textButtonColors(containerColor=Lavender,contentColor=Purple),
        contentPadding=PaddingValues(horizontal=2.dp,vertical=5.dp)) {
        Text(stringResource(short),fontSize=12.sp)
    }
}
