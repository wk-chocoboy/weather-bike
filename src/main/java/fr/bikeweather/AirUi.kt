package fr.bikeweather

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale

internal data class AirStyle(val label: String, val bar: Color, val background: Color, val text: Color, val tip: String)

private val scale = listOf(
    AirStyle(labelText(R.string.weather_air_good), Color(0xff29b6a4), Color(0xffdef7f2), Color(0xff09685e),
        labelText(R.string.weather_air_good_tip)),
    AirStyle(labelText(R.string.weather_air_fair), Color(0xff77c854), Color(0xffe9f7e7), Color(0xff2c6e35),
        labelText(R.string.weather_air_fair_tip)),
    AirStyle(labelText(R.string.weather_air_moderate), Color(0xffefbe3c), Color(0xfffff6d8), Color(0xff875609),
        labelText(R.string.weather_air_moderate_tip)),
    AirStyle(labelText(R.string.weather_air_poor), Color(0xfff28b47), Color(0xffffeade), Color(0xffa33e10),
        labelText(R.string.weather_air_poor_tip)),
    AirStyle(labelText(R.string.weather_air_bad), Color(0xffe75367), Color(0xffffe9ee), Color(0xffae1934),
        labelText(R.string.weather_air_bad_tip)),
    AirStyle(labelText(R.string.weather_air_extreme), Color(0xff945abf), Color(0xfff4e7fc), Color(0xff70349a),
        labelText(R.string.weather_air_extreme_tip))
)
private val unknown = AirStyle(labelText(R.string.common_unavailable), Color.LightGray, Color(0xfff4f4f8), Muted, "")
internal fun airStyle(index: Int?) = if (index == null) unknown else scale[airLevel(index)]

internal data class IndicatorStyle(val icon: Int, val background: Color, val ink: Color, val tint: Color = ink)
internal val rainBadge = IndicatorStyle(R.drawable.drop, Color(0xffe8f3ff), Color(0xff21579a))
internal val windBadge = IndicatorStyle(R.drawable.wind, WindTint, WindInk)
internal fun airBadge(index: Int?) = airStyle(index).let { IndicatorStyle(R.drawable.leaf, it.background, it.text) }

@Composable
internal fun Indicators(h: Hour, aqi: Int?, openWind: (() -> Unit)?, openRain: (() -> Unit)?, openAir: (() -> Unit)?) {
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Indicator(rainBadge, stringResource(R.string.weather_rain_badge, h.risk?.let { labelText(R.string.common_percent, it) } ?: labelText(R.string.common_missing)),
            action = stringResource(R.string.weather_rain_details), open = openRain)
        Indicator(windBadge, stringResource(R.string.weather_wind_badge, h.wind ?: labelText(R.string.common_missing), h.gust ?: labelText(R.string.common_missing)),
            action = stringResource(R.string.weather_wind_details), open = openWind)
        Indicator(airBadge(aqi), aqi?.let { stringResource(R.string.weather_air_badge, it, airStyle(it).label) } ?: stringResource(R.string.weather_air_missing),
            action = stringResource(R.string.weather_air_details), open = openAir)
    }
}

// Hors accueil, la ligne parente conserve le geste d’ouverture.
@Composable
internal fun Indicator(style: IndicatorStyle, label: String, compact: Boolean = false,
                       description: String? = null, action: String? = null, open: (() -> Unit)? = null) {
    Row(Modifier.clip(RoundedCornerShape(9.dp)).background(style.background)
        .then(if (open == null) Modifier else Modifier.clickable(onClickLabel = action, onClick = open))
        .padding(horizontal = if (compact) 4.dp else 7.dp, vertical = if (compact) 2.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)) {
        Icon(painterResource(style.icon), description, Modifier.size(if (compact) 13.dp else 16.dp), tint = style.tint)
        Text(label, color = style.ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable
internal fun AirCard(air: AirHour?, status: String, open: () -> Unit) {
    val style = airStyle(air?.index)
    WeatherCard(stringResource(R.string.weather_air_card, air?.index ?: labelText(R.string.common_missing)), stringResource(R.string.weather_air_action), R.drawable.air_landscape, open) {
        if (air != null) {
            Caption(style.label + if (air.dominant.isEmpty()) "" else stringResource(R.string.weather_dominant, air.dominant))
        } else if (status.isEmpty()) Caption(stringResource(R.string.weather_air_unavailable))
        if (status.isNotEmpty()) Caption(status)
    }
}

@Composable
private fun Landscape(modifier: Modifier) {
    Image(painterResource(R.drawable.air_landscape), null, modifier.aspectRatio(210f / 146f))
}

/** Le graphique commande le même sélecteur de départ que l’accueil. */
@Composable
internal fun AirDetail(f: Forecast, h: Hour, air: AirForecast?, status: String, close: () -> Unit, select: (Int) -> Unit) {
    val hour = air?.hours?.get(h.time)
    val style = airStyle(hour?.index)
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.weather_air_title), Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = close, modifier = Modifier.semantics { contentDescription = labelText(R.string.action_close) }) {
                        Text(stringResource(R.string.common_close), fontSize = 27.sp)
                    }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.fillMaxWidth().background(style.background, RoundedCornerShape(20.dp))) {
                        Box(Modifier.fillMaxWidth()) {
                            Landscape(Modifier.align(Alignment.BottomEnd).fillMaxWidth(.49f))
                            Column(Modifier.padding(14.dp).fillMaxWidth(.62f)) {
                                Text(time(h.time, f.zone, "dd/MM · HH:mm z"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(hour?.index?.toString() ?: stringResource(R.string.common_missing), fontSize = 46.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold)
                                Caption(stringResource(R.string.weather_european_index))
                                Text(style.label, color = style.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                scale.forEachIndexed { i, level ->
                                    Box(Modifier.weight(1f).height(10.dp).background(level.bar, CircleShape),
                                        contentAlignment = Alignment.Center) {
                                        if (hour != null && airLevel(hour.index) == i)
                                            Box(Modifier.size(10.dp).background(Ink, CircleShape).border(2.dp, Color.White, CircleShape))
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Caption(stringResource(R.string.weather_air_good))
                                Caption(stringResource(R.string.weather_air_extreme))
                            }
                        }
                    }
                    if (status.isNotEmpty()) Caption(status)
                    if (hour != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(painterResource(R.drawable.bike), null, Modifier.size(24.dp), tint = Purple)
                            Column {
                                Text(stringResource(R.string.weather_cycling), fontWeight = FontWeight.Bold)
                                Text(style.tip, fontSize = 14.sp, lineHeight = 20.sp)
                            }
                        }
                    } else if (status.isEmpty()) Caption(stringResource(R.string.weather_hour_missing))
                    AirChart(f, h, air, select)
                    if (hour != null) Pollutants(hour)
                    Caption(stringResource(R.string.weather_air_source))
                }
            }
        }
    }
}

@Composable
private fun AirChart(f: Forecast, h: Hour, air: AirForecast?, select: (Int) -> Unit) {
    val indices = f.hours.map { air?.hours?.get(it.time)?.index }
    val max = maxOf(60, indices.filterNotNull().maxOrNull() ?: 0)
    Column {
        Text(stringResource(R.string.weather_air_period, indices.size), fontWeight = FontWeight.Bold)
        Caption(stringResource(R.string.weather_air_select))
        Row(Modifier.fillMaxWidth().height(92.dp)) {
            indices.forEachIndexed { i, index ->
                val item = f.hours[i]
                val active = item.time == h.time
                val label = time(item.time, f.zone, "dd/MM HH:mm z")
                Box(Modifier.weight(1f).fillMaxHeight().testTag("air-hour-$i")
                    .semantics {
                        selected = active
                        contentDescription = labelText(R.string.weather_air_bar, label, index ?: labelText(R.string.weather_air_missing_value))
                    }.clickable { select(i) }.padding(horizontal = 2.dp, vertical = 6.dp),
                    contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().height(if (index == null) 2.dp else (4 + 74f * index / max).dp)
                        .background(airStyle(index).bar, CircleShape)
                        .then(if (active) Modifier.border(2.dp, Ink, CircleShape) else Modifier))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            f.hours.forEachIndexed { i, item ->
                if (i == indices.lastIndex || (i % 4 == 0 && indices.lastIndex - i >= 3))
                    Caption(time(item.time, f.zone, "HH'h'"))
            }
        }
    }
}

@Composable
private fun Pollutants(hour: AirHour) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.weather_pollutants), fontWeight = FontWeight.Bold)
            Caption(stringResource(R.string.weather_concentration))
        }
        hour.readings.forEach { (pollutant, reading) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(9.dp).background(airStyle(reading.index).bar, CircleShape))
                Text(pollutant.symbol, Modifier.width(48.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Caption(pollutant.label, Modifier.weight(1f))
                Text(reading.concentration?.let { String.format(Locale.FRANCE, "%.1f", it) } ?: stringResource(R.string.common_missing),
                    fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
