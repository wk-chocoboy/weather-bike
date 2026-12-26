package fr.bikeweather

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.platform.testTag


@Composable
internal fun Week(forecast: Forecast, air: AirForecast?, airStatus: String,
                  ride: Ride, now: Long, updated: Long, openTimes: (Long) -> Unit) {
    val days = forecast.days
    Text(stringResource(R.string.week_title), style = MaterialTheme.typography.titleLarge)
    if (days.isEmpty()) {
        Text(stringResource(R.string.error_week))
        return
    }
    val plans = remember(forecast,ride,now,updated,air) {
        days.associate { day ->
            val id = day.date.toEpochDay()
            val range = forecast.daySlots(id)
            id to range?.let {
                DepartureRules.rank(forecast.hours,now,updated,ride,air,it.first,it.count())
            }
        }
    }
    val best = plans.entries.filter { it.value?.pick != null }
        .maxByOrNull { (_,plan) -> plan!!.ratings[plan.pick!!].score!! }
    if (best != null && plans.values.none { it == null }) {
        val plan = requireNotNull(best.value)
        val pick = requireNotNull(plan.pick)
        val summary = departureSummary(plan,forecast.zone,now,pick)
        Column(Modifier.fillMaxWidth().background(Lavender,RoundedCornerShape(18.dp))
            .clickable { openTimes(best.key) }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.week_best_day),color=Purple,fontWeight=FontWeight.Bold)
            Text(time(plan.start,forecast.zone,"EEEE d MMM")+" · "+plan.ratings[pick].displayScore()+"/100",
                style=MaterialTheme.typography.titleLarge)
            Text(summary.title,color=WindInk)
            Caption(summary.reason)
        }
    } else Caption(stringResource(when {
        plans.values.any { it?.stale == true } -> R.string.slot_refresh
        plans.values.any { it == null } -> R.string.slot_missing
        plans.values.none { it?.ratings?.any { r -> r.score != null || r.hazard != null } == true } -> R.string.slot_missing
        else -> R.string.slot_none
    }))
    if (plans.values.any { it == null }) Caption(stringResource(R.string.week_short))
    if (days.size < 7) Caption(stringResource(R.string.week_partial, days.size))
    if (airStatus.isNotEmpty()) Caption(airStatus)
    Caption(stringResource(R.string.week_conditions))
    val format = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", uiLocale)
    Column {
        days.forEachIndexed { index, day ->
            val id = day.date.toEpochDay()
            val plan = plans[id]
            val pick = plan?.pick
            val offset = forecast.daySlots(id)?.first
            val hour = if (pick != null && offset != null) forecast.hours.getOrNull(offset + pick) else null
            val score = pick?.let { plan.ratings[it].displayScore() }
            val label = when {
                hour != null -> stringResource(R.string.week_start_at, time(maxOf(now,hour.time),forecast.zone))
                plan?.stale == true -> stringResource(R.string.slot_refresh)
                plan?.ratings?.any { it.score != null || it.hazard != null } == true -> stringResource(R.string.slot_none)
                else -> stringResource(R.string.slot_missing)
            }
            Row(Modifier.fillMaxWidth().testTag("weekDay-$index").clip(RoundedCornerShape(14.dp))
                .background(if (best?.key == id && plans.values.none { it == null }) Lavender else Color.White)
                .clickable(enabled = offset != null, onClickLabel = stringResource(R.string.week_times)) { openTimes(id) }
                .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start) {
                Column(Modifier.weight(1.65f)) {
                    Text(day.date.format(format).replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Bold,
                        fontSize = 14.sp, textAlign = TextAlign.Start)
                    Text(label, color = Muted, fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Start)
                }
                WeekMetrics(hour, air?.hours?.get(hour?.time)?.index, Modifier.padding(horizontal = 6.dp).width(80.dp))
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
                    Text(score?.let { "$it/100" } ?: stringResource(R.string.common_missing), Modifier.weight(1f),
                        fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.End)
                    Text(if (offset != null) stringResource(R.string.common_chevron) else "",
                        color = Purple, fontSize = 20.sp, modifier = Modifier.width(13.dp), textAlign = TextAlign.End)
                }
            }
            HorizontalDivider(color = Color(0xffedecf3))
        }
    }
}

@Composable
private fun WeekMetrics(hour: Hour?, aqi: Int?, modifier: Modifier) {
    val missing = stringResource(R.string.common_missing)
    val air = airBadge(aqi)
    Column(modifier.clip(RoundedCornerShape(9.dp))) {
        Row {
            WeekCell(Modifier.width(42.dp), hour?.temp?.let { stringResource(R.string.common_celsius_short, it.roundToInt()) }
                ?: missing, Color(0xfff3f2fa), Ink)
            WeekCell(Modifier.weight(1f), hour?.risk?.let { "$it%" }
                ?: missing, rainBadge.background, rainBadge.ink, rainBadge.icon)
        }
        Row {
            WeekCell(Modifier.width(42.dp), hour?.wind?.toString()
                ?: missing, windBadge.background, windBadge.ink, windBadge.icon)
            WeekCell(Modifier.weight(1f), aqi?.toString() ?: missing, air.background, air.ink, air.icon)
        }
    }
}

@Composable
private fun WeekCell(modifier: Modifier, value: String, background: Color, ink: Color, icon: Int? = null) {
    Row(modifier.background(background).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(12.dp), tint = ink)
        Text(value, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
            color = ink, textAlign = TextAlign.Center)
    }
}
