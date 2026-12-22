package fr.bikeweather

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.rememberPagerState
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
private val steps = listOf("Départ", "Mi-parcours", "Arrivée")
private fun Hour?.degrees() = this?.temp?.let { "${it.roundToInt()}°" } ?: "—"
private fun Hour?.rainLabel() = this?.risk?.let { "$it %" } ?: "—"
private fun elapsed(minutes: Int) = if (minutes < 60) "$minutes min"
    else "%d h %02d".format(minutes / 60, minutes % 60)

@Composable
internal fun TripScreen(model: TripModel, current: Place, profile: Ride, stamp: Long,
                        resumed: Boolean, settings: () -> Unit) {
    var keyOpen by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf<Boolean?>(null) }
    if (keyOpen) KeyDialog(model) { keyOpen = false }
    start?.let { AddressDialog(model, it, current) { start = null } }
    LaunchedEffect(stamp, resumed) { if (resumed) model.refresh(now()) }
    val path = model.route
    val forecasts = model.forecasts
    val hours = forecasts.firstOrNull()?.hours.orEmpty().filter { it.time + 3600 > stamp }.take(24)
    val selected = hours.find { it.time == model.departure } ?: hours.firstOrNull()
    val departure = maxOf(stamp, selected?.time ?: stamp)
    val zone = forecasts.firstOrNull()?.zone ?: ZoneId.systemDefault()
    val plan = if (path != null && selected != null) planTrip(path, forecasts, departure, profile, model.air) else null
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
            } else IconButton(::back, Modifier.semantics { contentDescription = "Retour" }) {
                Text("←", fontSize = 23.sp)
            }
            Text(page.label, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (page == TripPage.EDIT) AvatarButton(plan?.advice?.let { plan.stops.first().hour?.scene(it.wear) })
            IconButton(settings) {
                Icon(painterResource(R.drawable.sliders), "Réglages du trajet", Modifier.size(22.dp))
            }
        }
        key(page) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (page == TripPage.EDIT) {
                    TripPlaces(model) { if (model.configured) start = it else keyOpen = true }
                    if (!model.configured) {
                        AvatarRide(demoScene,Modifier.fillMaxWidth().height(162.dp))
                        Text("Prépare ta sortie à vélo", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("Choisis tes deux adresses pour voir la durée, la météo en chemin et ta tenue.")
                        TripButton("Ajouter ma clé openrouteservice") { keyOpen = true }
                        Caption("Une clé personnelle est nécessaire pour calculer le trajet. Les autres onglets fonctionnent sans clé.")
                    } else {
                        if (path != null) {
                            TripMap(path)
                            TripStats(path, profile, plan, zone)
                        } else if (model.pending.isBlank() && model.error.isBlank()) {
                            Caption("Choisis les deux lieux pour calculer l’itinéraire vélo.")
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
                                }) { Text(if (path == null) "Réessayer" else "Recharger la météo") }
                            }
                        }
                        ProfileRow(profile, settings)
                        if (plan != null && selected != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Heure de départ", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                Text(if (selected == hours.first()) "Maintenant" else time(departure, zone, "dd/MM · HH:mm"),
                                    fontSize = 13.sp, color = Purple, fontWeight = FontWeight.SemiBold)
                            }
                            key(hours.first().time) {
                                val pager = rememberPagerState(initialPage = hours.indexOf(selected)) { hours.size }
                                DeparturePicker(hours, zone, pager) { model.departure = it }
                            }
                            TripButton("Météo et tenue   →") {
                                model.selected = 0
                                model.page = TripPage.WEATHER
                            }
                            Caption("Durée estimée à vitesse constante, hors pauses et dénivelé. Heures du départ · ${zone.id}.")
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            if (model.bundledKey) Caption("Clé intégrée · Usage privé", Modifier.align(Alignment.CenterVertically))
                            else TextButton({ keyOpen = true }) { Text("Gérer ma clé") }
                            if (model.from != null || model.to != null) TextButton(model::clear) { Text("Effacer le trajet") }
                        }
                    }
                    Credits()
                } else if (plan != null) {
                    val first = model.from?.name.orEmpty().substringBefore(',')
                    val last = model.to?.name.orEmpty().substringBefore(',')
                    Text("$first → $last", fontWeight = FontWeight.Bold, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                    val route = requireNotNull(path)
                    Caption("${route.distanceLabel()} · ${elapsed(plan.ride.minutes)} · ${profile.speed} km/h · ${profile.effort.title}")
                    TripConditions(plan, zone, model.selected) { model.selected = it }
                    HorizontalDivider()
                    if (plan.advice != null) {
                        Outfit(plan.advice)
                        StoryButton(zone) { clock -> plan.story(zone, model.updated, clock, route.metres) }
                    } else Text("Température de départ indisponible. Impossible de conseiller une tenue.")
                    TripSummary(plan, zone, model.loadingAir)
                    Caption("Trois prévisions horaires aux heures de passage estimées · ${zone.id}. Des averses restent possibles entre ces points.")
                    Credits()
                    TripButton("Modifier le trajet") { model.page = TripPage.EDIT }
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
        Text("${profile.speed} km/h · ${profile.effort.title} · ${profile.sensitivity.title}",
            Modifier.weight(1f), color = Purple, fontSize = 13.sp)
        Text("›", color = Purple, fontSize = 22.sp)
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
                        Caption(if (index == 0) "Départ" else "Arrivée")
                        Text(place?.name ?: "Choisir un lieu", fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        IconButton(model::swap, Modifier.background(Color.White, CircleShape)
            .semantics { contentDescription = "Inverser le trajet" }, enabled = model.from != null || model.to != null) {
            Text("⇅", color = Purple, fontSize = 23.sp)
        }
    }
}

@Composable
private fun TripStats(path: CycleRoute, ride: Ride, plan: TripPlan?, zone: ZoneId) {
    val end = plan?.stops?.last()?.instant
    val day = if (plan != null && end != null && time(plan.stops.first().instant, zone, "dd/MM") != time(end, zone, "dd/MM"))
        time(end, zone, "dd/MM") else "Arrivée"
    val km = path.distanceLabel()
    val values = listOf(km, elapsed(rideMinutes(path.metres, ride.speed)), end?.let { time(it, zone) } ?: "—")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        values.forEachIndexed { index, text ->
            if (index != 0) VerticalDivider(Modifier.height(36.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (index == 1) Purple else Ink)
                Caption(listOf("Distance", "Durée estimée", day)[index])
            }
        }
    }
}

private fun CycleRoute.distanceLabel() = if (metres < 1000) "${metres.roundToInt()} m"
    else String.format(Locale.FRANCE, "%.1f km", metres / 1000)

@Composable
private fun TripConditions(plan: TripPlan, zone: ZoneId, selected: Int, select: (Int) -> Unit) {
    val day = time(plan.stops.first().instant, zone, "dd/MM")
    Caption("Départ le $day · ${zone.id}")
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
                Text("${stop.hour.degrees()} · ${stop.hour.rainLabel()}", fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
    val stop = plan.stops[selected]
    if (stop.hour == null) Caption("Météo indisponible à cette étape")
    else RideWeather(stop.hour, plan.advice, stop.aqi)
}

@Composable
private fun Credits() {
    val uri = LocalUriHandler.current
    Caption("© openrouteservice.org by HeiGIT · © OpenStreetMap contributors · Météo adaptée d’Open-Meteo · Air © CAMS")
    Row {
        TextButton({ uri.openUri("https://www.openstreetmap.org/copyright") }) { Text("Carte · ODbL") }
        TextButton({ uri.openUri("https://open-meteo.com/en/licence") }) { Text("Météo · CC BY 4.0") }
    }
}

@Composable
private fun TripSummary(plan: TripPlan, zone: ZoneId, loadingAir: Boolean) {
    SectionLabel("Sur le trajet")
    Caption("Maximum prévu au départ, à mi-parcours et à l’arrivée")
    val wet = plan.stops.indexOfFirst { it.hour?.let { h -> h.precipitation || (h.risk ?: 0) >= 30 } == true }
    val rain = when {
        wet >= 0 -> "${steps[wet]} · ${time(plan.stops[wet].instant, zone)}"
        plan.stops.any { it.hour?.risk == null } -> "Prévisions partielles"
        else -> "Risque faible"
    }
    TripMetric("Pluie · ${plan.rain?.let { "$it %" } ?: "—"}", rain, R.drawable.rain_landscape, plan, zone) {
        it.hour.rainLabel()
    }
    TripMetric("Vent · ${plan.wind ?: "—"} km/h", "Rafales ${plan.gust ?: "—"} km/h",
        R.drawable.wind_landscape, plan, zone) {
        "${it.hour?.wind ?: "—"} km/h · Rafales ${it.hour?.gust ?: "—"} km/h"
    }
    val air = when {
        loadingAir -> "Chargement…"
        plan.aqi == null -> "Indice indisponible"
        else -> airStyle(plan.aqi).label
    }
    TripMetric("Air · AQI ${plan.aqi ?: "—"}", air, R.drawable.air_landscape, plan, zone) { stop ->
        stop.aqi?.let { "$it · ${airStyle(it).label}" } ?: "—"
    }
    if (plan.partial && !loadingAir) Caption("Données partielles")
}

@Composable
private fun TripMetric(title: String, subtitle: String, image: Int, plan: TripPlan, zone: ZoneId,
                       detail: (Passage) -> String) {
    var open by remember { mutableStateOf(false) }
    Column {
        WeatherCard(title, if (open) "Replier" else "Détail par étape", image, { open = !open }) {
            Caption(subtitle)
        }
        if (open) plan.stops.forEachIndexed { i, stop ->
            Caption("${steps[i]} · ${time(stop.instant, zone)}  ·  ${detail(stop)}", Modifier.padding(vertical = 5.dp))
        }
    }
}
