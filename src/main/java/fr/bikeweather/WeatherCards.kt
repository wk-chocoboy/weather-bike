package fr.bikeweather

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.ZoneId
import kotlin.math.roundToInt

internal val WindTint = Color(0xffe2f6f1)
internal val WindInk = Color(0xff09655f)
@Composable
private fun Hour.origin() = direction?.let { androidx.compose.ui.res.stringArrayResource(R.array.weather_compass)[(it / 22.5).roundToInt().mod(16)] } ?: labelText(R.string.common_missing)

/** L’action occupe toute la carte. La zone de texte reste séparée du paysage. */
@Composable
internal fun WeatherCard(title: String, action: String, image: Int, badge: IndicatorStyle,
                         open: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Lavender)
        .clickable(onClickLabel = action, role = Role.Button, onClick = open)) {
        Image(painterResource(image), null,
            Modifier.align(Alignment.BottomEnd).fillMaxWidth(.36f).aspectRatio(210f / 146f))
        Column(Modifier.fillMaxWidth(.64f).padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Indicator(badge, title)
            content()
            Text(action, color = Purple, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(32.dp)
            .background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.common_chevron), color = Purple, fontSize = 24.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun RainCard(h: Hour, zone: ZoneId, open: () -> Unit) {
    WeatherCard(stringResource(R.string.weather_rain_card, h.risk?.let { labelText(R.string.common_percent, it) } ?: labelText(R.string.common_missing)), stringResource(R.string.weather_rain_details), R.drawable.rain_landscape, rainBadge,
        open) {
        val amount = h.mm?.let { stringResource(R.string.weather_amount, it.toString().replace('.', ',')) } ?: stringResource(R.string.weather_amount_missing)
        Caption(stringResource(R.string.weather_rain_period, time(h.time, zone), time(h.time + 3600, zone), amount))
    }
}

@Composable
internal fun WindCard(h: Hour, open: () -> Unit) {
    WeatherCard(stringResource(R.string.weather_wind_card, h.wind ?: labelText(R.string.common_missing)), stringResource(R.string.weather_wind_action), R.drawable.wind_landscape, windBadge, open) {
        Caption(stringResource(R.string.weather_wind_origin, h.origin(), h.gust ?: labelText(R.string.common_missing)))
    }
}

/** Utilise les séries déjà disponibles et le même départ que la fiche de l’air. */
@Composable
internal fun WeatherDetail(f: Forecast, h: Hour, rain: Boolean, close: () -> Unit, plan: (() -> Unit)?, select: (Int) -> Unit) {
    val missing = stringResource(R.string.common_missing)
    val colors = weatherColors(rain)
    fun level(value: Int) = (value / if (rain) 20 else 6).coerceIn(0,4)
    fun amount(hour: Hour) = hour.mm?.let { labelText(R.string.week_amount, it) } ?: missing
    fun speed(value: Int?) = value?.let { labelText(R.string.common_speed, it) } ?: missing
    fun primary(hour: Hour) = if (rain) hour.risk?.let { labelText(R.string.common_percent, it) } ?: missing else speed(hour.wind)
    val value = if (rain) h.risk else h.wind
    val bars = weatherBars(f.hours, rain)
    val tip = when {
        value == null -> R.string.weather_hour_missing
        rain && (h.mm ?: 0.0) >= DepartureRules.dangerRain -> R.string.slot_heavy
        rain && (value >= 30 || (h.mm ?: 0.0) > 0) -> R.string.rain_jacket
        rain -> R.string.rain_check
        value >= DepartureRules.dangerWind || (h.gust ?: 0) >= DepartureRules.dangerGust -> R.string.slot_wind_danger
        else -> R.string.wind_check
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (rain) R.string.weather_rain else R.string.weather_wind_title),
                        Modifier.weight(1f),style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = close, modifier = Modifier.semantics { contentDescription = labelText(R.string.action_close) }) {
                        Text(stringResource(R.string.common_close), fontSize = 27.sp)
                    }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(if (rain) Color(0xffe6f3ff) else WindTint)) {
                        Text(time(h.time,f.zone,"dd/MM · HH:mm z"),Modifier.padding(start=14.dp,top=12.dp),fontWeight=FontWeight.Bold)
                        Box(Modifier.fillMaxWidth()) {
                            Image(painterResource(if (rain) R.drawable.rain_landscape else R.drawable.wind_landscape),
                                null,Modifier.align(Alignment.BottomEnd).fillMaxWidth(.46f).aspectRatio(210f/146f))
                            Column(Modifier.fillMaxWidth(.54f).padding(start=14.dp,top=6.dp,bottom=8.dp)) {
                                Text(primary(h),fontSize=28.sp,fontWeight=FontWeight.Bold,lineHeight=34.sp)
                                Caption(stringResource(if (rain) R.string.week_probability else R.string.wind_mean))
                                Text(if (rain) amount(h) else stringResource(R.string.weather_gust)+" "+speed(h.gust),
                                    fontWeight=FontWeight.Bold,color=if (rain) Color(0xff205398) else WindInk)
                            }
                        }
                        Column(Modifier.padding(12.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                colors.forEachIndexed { i, color ->
                                    Box(Modifier.weight(1f).height(10.dp).background(Color(color), CircleShape),contentAlignment=Alignment.Center) {
                                        if (value != null && level(value)==i) Box(Modifier.size(10.dp).background(Ink,CircleShape).border(2.dp,Color.White,CircleShape))
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                                Caption(if (rain) "0 %" else speed(0))
                                Caption(if (rain) "100 %" else "≥ "+speed(24))
                            }
                        }
                    }
                    val options = if (rain) listOf(R.string.rain_jacket,R.string.rain_check,R.string.slot_heavy)
                        else listOf(R.string.wind_check,R.string.slot_wind_danger)
                    CyclingAdvice(stringResource(tip), (options + R.string.weather_hour_missing).map { stringResource(it) })
                    Column {
                        SectionLabel(stringResource(R.string.weather_air_period,bars.size))
                        Caption(stringResource(R.string.weather_air_select))
                        HourlyChart(if (rain) "rain" else "wind", f.hours,f.zone,f.hours.indexOf(h),bars,
                            if (rain) 100 else maxOf(60,bars.maxOf { it.height ?: 0 }),select)
                    }
                    SectionLabel(time(h.time,f.zone)+" – "+time(h.time+3600,f.zone))
                    if (rain) {
                        Caption(stringResource(R.string.week_total,amount(h)))
                        Caption(stringResource(R.string.week_probability)+" · "+primary(h))
                        val peak = f.hours.filter { it.risk != null }.maxByOrNull { it.risk!! }
                        if (peak != null) Caption(stringResource(R.string.rain_peak,primary(peak),
                            time(peak.time,f.zone,"dd/MM HH:mm")))
                    } else {
                        Text("● "+stringResource(R.string.wind_mean)+" · "+speed(h.wind),color=WindInk)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(Color(0xff87daca),CircleShape))
                            Text(" "+stringResource(R.string.weather_gust)+" · "+speed(h.gust))
                        }
                        Caption(stringResource(R.string.weather_origin)+" · "+h.origin())
                    }
                    if (plan != null) PlanButton(plan)
                }
            }
        }
    }
}

@Composable
internal fun PlanButton(plan: () -> Unit) {
    Button(onClick = plan, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.when_plan))
    }
}

@Composable
internal fun CyclingAdvice(text: String, variants: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(painterResource(R.drawable.bike), null, Modifier.size(24.dp), tint = Purple)
        Column(Modifier.weight(1f)) {
            SectionLabel(stringResource(R.string.weather_cycling))
            val measurer = rememberTextMeasurer()
            val style = LocalTextStyle.current.copy(fontSize = 14.sp, lineHeight = 20.sp)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val lines = variants.maxOf {
                    measurer.measure(it, style, constraints = constraints.copy(minWidth = 0)).lineCount
                }.coerceAtLeast(2)
                Text(text, style = style, minLines = lines)
            }
        }
    }
}

internal fun weatherColors(rain: Boolean) = if (rain) listOf(0xffcde9fc,0xff96cdf6,0xff60a6e2,0xff347bc6,0xff2056a3)
        else listOf(0xffbdebe2,0xff71cdbb,0xff28aa99,0xff138577,0xff0c5d58)

internal val gustBar = Color(0xff87daca)
internal val meanBar = Color(0xff148679)

internal fun weatherBars(hours: List<Hour>, rain: Boolean): List<HourBar> {
    val missing = labelText(R.string.common_missing)
    val colors = weatherColors(rain)
    fun primary(hour: Hour) = hour.risk?.let { labelText(R.string.common_percent, it) } ?: missing
    fun amount(hour: Hour) = hour.mm?.let { labelText(R.string.week_amount, it) } ?: missing
    return hours.map { item ->
        if (rain) HourBar(item.risk, Color(colors[((item.risk ?: 0) / 20).coerceIn(0,4)]), primary(item) + " · " + amount(item))
        else HourBar(listOfNotNull(item.wind,item.gust).maxOrNull(), gustBar,
            labelText(R.string.weather_wind_badge,item.wind ?: missing,item.gust ?: missing), item.wind, meanBar)
    }
}
