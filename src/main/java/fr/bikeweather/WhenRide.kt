package fr.bikeweather

import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import java.time.Instant
import java.time.ZoneId
import kotlin.math.*

internal fun comparisonTime(instant: Long, now: Long, zone: ZoneId): String {
    val local = Instant.ofEpochSecond(instant).atZone(zone)
    val date = local.toLocalDate()
    val today = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
    val label = time(instant,zone,if (local.minute == 0) "H 'h'" else "HH:mm")
    return when (date) {
        today -> label
        today.plusDays(1) -> labelText(R.string.common_pair,labelText(R.string.slot_tomorrow),label)
        else -> time(instant,zone,"dd/MM HH:mm")
    }
}

// Garder le niveau et la note affichée du même côté des seuils (69,9 reste à 69).
internal fun DepartureRating.displayScore() = score?.toInt()

@Composable
internal fun WhenRide(f: Forecast, ride: Ride, now: Long, updated: Long, air: AirForecast?,
                      airStatus: String, day: Long?, chosen: Long?, sync: (Long) -> Unit, reset: () -> Unit, choose: (Long) -> Unit) {
    val slots = remember(f,day) { day?.let { f.daySlots(it) } }
    val offset = slots?.first ?: 0
    val count = slots?.count() ?: DepartureRules.horizon
    val plan = remember(f,ride,now,updated,air,day) { DepartureRules.rank(f.hours,now,updated,ride,air,offset,count) }
    val hours = remember(f,day) { f.hours.drop(offset).take(count) }
    val selected = hours.departureIndex(chosen, offset, if (day != null) plan.pick else null)
    fun departure(index: Int) = if (offset + index == 0) 0L else hours[index].time
    fun select(index: Int) = sync(departure(index))
    val current = hours[selected]
    val rating = plan.ratings.getOrNull(selected) ?: DepartureRating()
    val summary = departureSummary(plan,f.zone,now,selected)
    val pick = plan.pick
    val best = hours[pick ?: selected]
    val bestKit = remember(f,best,ride,now) { f.outfit(best,ride,now) }
    val tap = if (pick == null) Modifier else Modifier.clickable { select(pick) }
    if (day != null) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (slots == null) stringResource(R.string.slot_missing) else
            stringResource(R.string.week_selection,time(hours.first().time,f.zone,"EEE dd/MM")),
            Modifier.weight(1f),fontWeight=FontWeight.Bold)
        TextButton(onClick=reset) { Text(stringResource(R.string.reset_day)) }
    }
    if (day != null && slots == null) return
    Row(Modifier.fillMaxWidth().background(Lavender,RoundedCornerShape(18.dp)).then(tap).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.slot_sparkles),null,Modifier.size(17.dp),tint = windBadge.ink)
                Spacer(Modifier.width(5.dp))
                Text(summary.title.substringBefore(": ").trimEnd(),fontWeight = FontWeight.SemiBold,fontSize = 13.sp,color = Purple)
            }
            if (pick != null) Text(summary.title.substringAfter(": "),fontWeight = FontWeight.Bold,
                fontSize = 23.sp,lineHeight = 27.sp)
            Text(summary.reason,color = if (pick != null) Color(0xff19674e) else Muted,
                fontSize = 13.sp,lineHeight = 17.sp,fontWeight = FontWeight.Medium)
            if (pick != null) Caption(if (pick + offset == 0) stringResource(R.string.when_now)
                else stringResource(R.string.when_best,time(best.time,f.zone)))
        }
        if (pick != null) AnimatedRide(best,bestKit,Modifier.fillMaxWidth(.39f).aspectRatio(1.21f))
    }
    val slice = remember(f, hours) { f.copy(hours = hours) }
    DepartureChart(slice, plan, selected, air, ::select)
    val blocked = plan.blockReason(selected)
    val startTrip = { if (blocked == null) choose(departure(selected)) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Button(enabled = blocked == null, modifier = Modifier.testTag("whenChoose").heightIn(min = 48.dp),
            onClick = startTrip) {
            Icon(painterResource(R.drawable.route), null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(when {
                blocked != null -> stringResource(blocked)
                else -> stringResource(R.string.plan_short) + " · " +
                    time(if (selected + offset == 0) now else current.time, f.zone, "d MMM HH:mm")
            })
        }
    }
    HorizontalDivider()
    DepartureDetails(f,current,ride,now,rating,air,plan.stale)
    var detail by rememberSaveable(day) { mutableStateOf("") }
    val close = { detail = "" }
    val launch = startTrip.takeIf { blocked == null }
    RainCard(current, f.zone) { detail = "rain" }
    WindCard(current) { detail = "wind" }
    AirCard(air?.hours?.get(current.time), airStatus) { detail = "air" }
    when (detail) {
        "rain", "wind" -> WeatherDetail(slice, current, detail == "rain", close, launch, ::select)
        "air" -> AirDetail(slice, current, air, airStatus, close, launch, ::select)
    }
}

@Composable
private fun durationText(minutes: Int) = when {
    minutes < 60 -> stringResource(R.string.common_minutes,minutes)
    minutes % 60 == 0 -> stringResource(R.string.when_hour,minutes/60)
    else -> stringResource(R.string.trip_duration,minutes/60,minutes%60)
}

@Composable
private fun DurationMenu(minutes: Int, change: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true },colors = ButtonDefaults.textButtonColors(containerColor = Lavender)) {
            Text(stringResource(R.string.when_duration,durationText(minutes)))
        }
        DropdownMenu(expanded = open,onDismissRequest = { open = false }) {
            for (value in 15..180 step 15) DropdownMenuItem(text = { Text(durationText(value)) },
                onClick = { open = false; change(value) })
        }
    }
}

@Composable
private fun DepartureDetails(f: Forecast, hour: Hour, ride: Ride, now: Long, rating: DepartureRating,
                             air: AirForecast?, stale: Boolean) {
    val start = max(now,hour.time)
    val grade = rating.grade()
    val score = rating.displayScore()
    val missing = stringResource(R.string.common_missing)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (hour == f.hours.first()) stringResource(R.string.common_now)
            else stringResource(R.string.when_start,comparisonTime(start,now,f.zone)),
            Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
        val title = stringResource(grade.label)
        Text(if (score == null) title else stringResource(R.string.when_grade,title,score),
            Modifier.background(grade.color.copy(alpha=.18f),RoundedCornerShape(9.dp)).padding(6.dp),
            color = if (rating.hazard != null) grade.color else Ink,fontSize = 12.sp)
    }
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.common_celsius,hour.temp?.roundToInt() ?: missing))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(windBadge.icon),stringResource(R.string.weather_wind),Modifier.size(17.dp),tint = rainBadge.ink)
            Text(stringResource(R.string.common_speed,hour.wind ?: missing))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(rainBadge.icon),stringResource(R.string.weather_rain),Modifier.size(17.dp),tint = Purple)
            Text(stringResource(R.string.weather_amount,hour.mm?.toString()?.replace('.',',') ?: missing))
        }
        val index = air?.hours?.get(hour.time)?.index
        Indicator(airBadge(index), stringResource(R.string.when_air, index ?: missing), compact = true)
    }
    if (score == null) {
        Text(stringResource(rating.hazard?.label() ?: if (stale) R.string.slot_refresh else R.string.slot_coverage),
            color = if (rating.hazard != null) grade.color else Muted)
        return
    }
    val advice = remember(f,hour,ride,now) { f.outfit(hour,ride,now) }
    val kit = advice?.highlights().orEmpty()
    if (kit.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(painterResource(kit.first().illustration()),null,Modifier.size(36.dp))
        Column {
            SectionLabel(stringResource(R.string.when_kit))
            Caption(kit.joinToString(" · ") { it.label })
        }
    }
}

@Composable
internal fun DepartureComparison(metric: Metric, extraGap: Dp, content: @Composable () -> Unit) {
    var info by remember(metric) { mutableStateOf(false) }
    val (heading, help) = when (metric) {
        Metric.SCORE -> R.string.when_score to R.string.when_about
        Metric.RAIN -> R.string.metric_rain_title to R.string.metric_rain_help
        Metric.WIND -> R.string.metric_wind_title to R.string.metric_wind_help
        Metric.AIR -> R.string.metric_air_title to R.string.metric_air_help
    }
    val measure = rememberTextMeasurer()
    val headingStyle = LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 16.sp)
    val width = listOf(R.string.when_score, R.string.metric_wind_title, R.string.metric_air_title,
        R.string.metric_rain_title).map { stringResource(it) }.maxOf { measure.measure(it, headingStyle).size.width }
    Column(Modifier.fillMaxWidth().padding(top = extraGap), verticalArrangement = Arrangement.spacedBy(extraGap)) {
        Row(Modifier.heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.when_compare), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(heading), Modifier.width(with(LocalDensity.current) { width.toDp() }).testTag("metric-help")
                .clickable(role = androidx.compose.ui.semantics.Role.Button) { info = true }
                .padding(vertical = 5.dp), color = Purple, style = headingStyle, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        if (info) AlertDialog(onDismissRequest = { info = false },
            title = { Text(stringResource(heading).removeSuffix(" ⓘ")) },
            text = { Text(stringResource(help), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { info = false }) { Text(stringResource(R.string.action_close)) } })

        Column { content() }
        Box(Modifier.fillMaxWidth().heightIn(min = 28.dp).testTag("metric-legend"),
            contentAlignment = Alignment.Center) {
            key(metric) { MetricLegend(metric) }
        }
    }
}

@Composable
private fun GradeLegend() {
    val grades = DepartureGrade.entries.filter { it != DepartureGrade.UNKNOWN }
    val full = grades.map { stringResource(it.label) }
    val compact = grades.map {
        stringResource(when (it) {
            DepartureGrade.GOOD -> R.string.when_good
            DepartureGrade.FAIR -> R.string.when_fair
            DepartureGrade.BAD -> R.string.when_bad
            else -> it.label
        })
    }
    val measure = rememberTextMeasurer(cacheSize = 24)
    val style = LocalTextStyle.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fixed = with(LocalDensity.current) { (6.dp.roundToPx()+2.dp.roundToPx())*grades.size + 4.dp.roundToPx()*4 }
        val (labels,size) = remember(constraints.maxWidth,measure,style,full,compact,fixed) {
            listOf(full to 11,full to 10,compact to 11,compact to 10).firstOrNull { (names,spSize) ->
                fixed + names.sumOf { measure.measure(it,style.copy(fontSize = spSize.sp),softWrap = false).size.width } <= constraints.maxWidth
            } ?: (compact to 10)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth),
            horizontalArrangement = Arrangement.spacedBy(4.dp,Alignment.CenterHorizontally)) {
            grades.forEachIndexed { index, grade ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(6.dp).background(grade.color,RoundedCornerShape(3.dp)))
                    Text(labels[index],Modifier.padding(start = 2.dp),color = Muted,fontSize = size.sp,
                        maxLines = 1,softWrap = false)
                }
            }
        }
    }
}

@Composable
internal fun RideTabs(week: Boolean, filtered: Boolean, ride: Ride,
                      settings: (Ride) -> Unit, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.tab_when),Modifier.weight(1f),style = MaterialTheme.typography.titleLarge)
        DurationMenu(ride.minutes) { settings(ride.copy(minutes = it)) }
    }
    Row(Modifier.fillMaxWidth().background(Color(0xfff3f2f8),RoundedCornerShape(24.dp)).padding(4.dp)) {
        listOf(true,false).forEach { isWeek ->
            val title = when {
                isWeek -> R.string.tab_week
                filtered -> R.string.filtered_day
                else -> R.string.next_hours
            }
            Button(onClick = { change(isWeek) },
                modifier = Modifier.weight(1f).testTag(if (isWeek) "tab-WEEK" else "tab-HOURS"),
                colors = ButtonDefaults.buttonColors(containerColor=if (week==isWeek) Ink else Color.Transparent,
                    contentColor=if (week==isWeek) Color.White else Purple),
                contentPadding=PaddingValues(5.dp)) { Text(stringResource(title),fontSize=13.sp) }
        }
    }
}

internal enum class Metric { SCORE, RAIN, WIND, AIR }

@Composable
private fun MetricFilters(selected: Metric, choose: (Metric) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.Center) {
        Metric.entries.forEach { metric ->
            val (badge, label) = when (metric) {
                Metric.SCORE -> scoreBadge to "Biking Score"
                Metric.RAIN -> rainBadge to stringResource(R.string.weather_rain)
                Metric.WIND -> windBadge to stringResource(R.string.weather_wind)
                Metric.AIR -> airFilterBadge to "AQI"
            }
            val active = metric == selected
            val solid = active && metric != Metric.AIR
            val ink = if (solid) Color.White else badge.ink
            val shape = RoundedCornerShape(16.dp)
            Box(Modifier.heightIn(min = 40.dp)
                .testTag("metric-${metric.name}")
                .selectable(active, role = androidx.compose.ui.semantics.Role.RadioButton) { choose(metric) }
                .padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                Row(Modifier.background(if (solid) badge.ink else badge.background, shape)
                    .then(if (active) Modifier.border(1.5.dp, badge.ink, shape) else Modifier)
                    .padding(horizontal = 7.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(badge.icon), null, Modifier.size(13.dp), tint = ink)
                    Spacer(Modifier.width(3.dp))
                    Text(label, color = ink, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MetricLegend(metric: Metric) {
    val labels = when (metric) {
        Metric.WIND -> listOf(stringResource(R.string.wind_mean), stringResource(R.string.weather_gust))
        Metric.RAIN -> listOf("0–19%", "20–39%", "40–59%", "60–79%", "80–100%")
        Metric.AIR -> stringResource(R.string.metric_air_key).split('|')
        Metric.SCORE -> return GradeLegend()
    }
    val colors = when (metric) {
        Metric.WIND -> listOf(meanBar, gustBar)
        Metric.RAIN -> weatherColors(true).map { Color(it) }
        Metric.AIR -> airBarColors
        Metric.SCORE -> return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            labels.forEachIndexed { index, label ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(6.dp).background(colors[index], RoundedCornerShape(3.dp)))
                    Text(label, Modifier.padding(start = 2.dp), color = Muted, fontSize = 10.sp,
                        maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
internal fun DepartureChart(slice: Forecast, plan: DeparturePlan, selected: Int,
                            air: AirForecast?, select: (Int) -> Unit, extraGap: Dp = 0.dp) {
    val hours = slice.hours
    val current = hours[selected]
    var metric by rememberSaveable { mutableStateOf(Metric.SCORE) }
    DepartureComparison(metric, extraGap) {
        MetricFilters(metric) { metric = it }
        Spacer(Modifier.height(4.dp + extraGap))
        when (metric) {
            Metric.AIR -> AirChart(slice, current, air, false, select)
            Metric.RAIN, Metric.WIND -> {
                val rain = metric == Metric.RAIN
                val data = weatherBars(hours, rain)
                HourlyChart(if (rain) "rain" else "wind", hours, slice.zone, selected, data,
                    if (rain) 100 else maxOf(60, data.maxOf { it.height ?: 0 }), select)
            }
            Metric.SCORE -> {
                val bars = hours.indices.map { i ->
                    val result = plan.ratings.getOrNull(i) ?: DepartureRating()
                    val grade = result.grade()
                    val score = result.displayScore()
                    val detail = if (score == null) stringResource(grade.label)
                        else "$score/100 · " + stringResource(grade.label)
                    HourBar(if (result.hazard != null) 0 else score,grade.color,detail)
                }
                HourlyChart("score",hours,slice.zone,selected,bars,100,select)
            }
        }
    }
}
