package fr.bikeweather

import androidx.compose.foundation.*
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
                      airStatus: String, day: Long?, chosen: Long, sync: (Long) -> Unit, reset: () -> Unit, choose: (Long) -> Unit) {
    val slots = remember(f,day) { day?.let { f.daySlots(it) } }
    val offset = slots?.first ?: 0
    val count = slots?.count() ?: DepartureRules.horizon
    val plan = remember(f,ride,now,updated,air,day) { DepartureRules.rank(f.hours,now,updated,ride,air,offset,count) }
    val hours = remember(f,day) { f.hours.drop(offset).take(count) }
    var selection by rememberSaveable(hours.first().time,ride.minutes,day) {
        val existing = hours.indexOfFirst { it.time == chosen }.takeIf { it >= 0 && day == null }
        mutableIntStateOf(existing ?: plan.pick ?: 0)
    }
    val selected = selection.coerceIn(hours.indices)
    fun select(index: Int) {
        selection = index
        if (offset + index < DepartureRules.horizon) sync(if (offset + index == 0) 0L else hours[index].time)
    }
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
                Icon(painterResource(R.drawable.slot_sparkles),null,Modifier.size(17.dp),tint = Purple)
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
    DepartureComparison {
        val bars = hours.indices.map { i ->
            val result = plan.ratings.getOrNull(i) ?: DepartureRating()
            val grade = result.grade()
            val score = result.displayScore()
            val detail = if (score == null) stringResource(grade.label)
                else "$score/100 · " + stringResource(grade.label)
            HourBar(if (result.hazard != null) 0 else score,grade.color,detail)
        }
        HourlyChart("score",hours,f.zone,selected,bars,100,::select)
    }
    val startTrip = { choose(if (selected + offset == 0) 0L else current.time) }
    val enabled = rating.score != null
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Button(enabled = enabled, modifier = Modifier.testTag("whenChoose").heightIn(min = 48.dp),
            onClick = startTrip) {
            Icon(painterResource(R.drawable.route), null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(when {
                rating.hazard != null -> stringResource(R.string.when_blocked)
                plan.stale -> stringResource(R.string.slot_refresh)
                !enabled -> stringResource(R.string.when_unknown)
                else -> stringResource(R.string.plan_short) + " · " +
                    time(if (selected + offset == 0) now else current.time, f.zone, "d MMM HH:mm")
            })
        }
    }
    HorizontalDivider()
    DepartureDetails(f,current,ride,now,rating,air,plan.stale)
    val slice = remember(f, hours) { f.copy(hours = hours) }
    var detail by rememberSaveable(day) { mutableStateOf("") }
    val close = { detail = "" }
    val launch = startTrip.takeIf { enabled }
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
            Icon(painterResource(R.drawable.wind),stringResource(R.string.weather_wind),Modifier.size(17.dp),tint = Purple)
            Text(stringResource(R.string.common_speed,hour.wind ?: missing))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.drop),stringResource(R.string.weather_rain),Modifier.size(17.dp),tint = Purple)
            Text(stringResource(R.string.weather_amount,hour.mm?.toString()?.replace('.',',') ?: missing))
        }
        Text(stringResource(R.string.when_air,air?.hours?.get(hour.time)?.index ?: missing))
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
internal fun DepartureComparison(content: @Composable () -> Unit) {
    var info by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.when_compare),Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { info = true },contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(stringResource(R.string.when_score),fontSize = 12.sp)
            }
        }
        if (info) AlertDialog(onDismissRequest = { info = false },
            title = { Text(stringResource(R.string.when_compare)) },
            text = { Text(stringResource(R.string.when_about),Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { info = false }) { Text(stringResource(R.string.action_close)) } })

        content()
        GradeLegend()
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
        listOf(false,true).forEach { isWeek ->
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
