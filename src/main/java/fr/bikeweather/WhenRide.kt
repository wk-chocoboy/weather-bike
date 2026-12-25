package fr.bikeweather

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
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
import kotlinx.coroutines.launch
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
                      settings: (Ride) -> Unit, choose: (Long) -> Unit) {
    val plan = remember(f,ride,now,updated,air) { DepartureRules.rank(f.hours,now,updated,ride,air) }
    val hours = remember(f) { f.hours.take(DepartureRules.horizon) }
    // Une exploration du graphique ne change pas la sélection d’Aujourd’hui.
    val pager = key(hours.first().time,ride) {
        rememberPagerState(initialPage = plan.pick ?: 0) { hours.size }
    }
    val selected = pager.currentPage.coerceIn(hours.indices)
    val current = hours[selected]
    val rating = plan.ratings.getOrNull(selected) ?: DepartureRating()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.tab_when),Modifier.weight(1f),style = MaterialTheme.typography.titleLarge)
        DurationMenu(ride.minutes) { settings(ride.copy(minutes = it)) }
    }
    val summary = departureSummary(plan,f.zone,now,selected)
    val pick = plan.pick
    val best = hours[pick ?: selected]
    val bestKit = remember(f,best,ride,now) { f.outfit(best,ride,now) }
    val scope = rememberCoroutineScope()
    val tap = if (pick == null) Modifier else Modifier.clickable {
        scope.launch { pager.animateScrollToPage(pick) }
    }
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
            if (pick != null) Caption(if (pick == 0) stringResource(R.string.when_now)
                else stringResource(R.string.when_best,time(best.time,f.zone)))
        }
        if (pick != null) AnimatedRide(best,bestKit,Modifier.fillMaxWidth(.39f).aspectRatio(1.21f))
    }
    DepartureComparison(hours, f.zone, pager, plan) {}
    HorizontalDivider()
    DepartureDetails(f,current,ride,now,rating,air,plan.stale)
    Button(enabled = rating.score != null && !pager.isScrollInProgress,modifier = Modifier.testTag("whenChoose").fillMaxWidth().heightIn(min = 48.dp),
        onClick = { choose(if (selected == 0) 0L else current.time) }) {
        Text(when {
            rating.hazard != null -> stringResource(R.string.when_blocked)
            plan.stale -> stringResource(R.string.slot_refresh)
            rating.score == null -> stringResource(R.string.when_unknown)
            else -> stringResource(R.string.when_plan)
        })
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
    val end = start+ride.minutes*60L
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
    val gust = f.hours.filter { it.time >= hour.time && it.time < end }.mapNotNull { it.gust }.maxOrNull()
    val later = f.hours.firstOrNull { it.time >= end && it.time < end+3*3600 &&
        (it.gust ?: 0) >= DepartureRules.capGust }
    Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(R.drawable.wind),null,Modifier.size(34.dp),tint = Purple)
        Column {
            SectionLabel(stringResource(R.string.when_return,comparisonTime(end,now,f.zone)))
            if (later != null && (gust ?: 0) < DepartureRules.capGust)
                Caption(stringResource(R.string.when_later,later.gust!!,comparisonTime(later.time,now,f.zone)))
            else if (gust != null) Caption(stringResource(R.string.when_gust,gust))
        }
    }
}

@Composable
internal fun DepartureComparison(
    hours: List<Hour>, zone: ZoneId, pager: PagerState, plan: DeparturePlan, choose: (Long) -> Unit
) {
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

        DeparturePicker(hours, zone, pager, plan, choose)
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
