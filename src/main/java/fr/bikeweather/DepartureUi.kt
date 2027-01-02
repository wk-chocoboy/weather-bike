package fr.bikeweather

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId

internal enum class DepartureGrade(val color: Color, val label: Int) {
    IDEAL(Color(0xff08794f),R.string.slot_ideal),
    GOOD(Color(0xff85c84b),R.string.slot_good),
    FAIR(Color(0xfff1c137),R.string.slot_fair),
    BAD(Color(0xffe98a3b),R.string.slot_bad),
    DANGER(Color(0xffbb242c),R.string.slot_danger),
    UNKNOWN(Color.Transparent,R.string.slot_missing)
}

internal fun DepartureRating.grade() = when {
    hazard != null -> DepartureGrade.DANGER
    score == null -> DepartureGrade.UNKNOWN
    score >= DepartureRules.ideal -> DepartureGrade.IDEAL
    score >= DepartureRules.favorable -> DepartureGrade.GOOD
    score >= DepartureRules.marginal -> DepartureGrade.FAIR
    else -> DepartureGrade.BAD
}

internal fun Hazard.label() = when (this) {
    Hazard.STORM -> R.string.slot_storm
    Hazard.ICE -> R.string.slot_ice
    Hazard.WIND -> R.string.slot_wind_danger
    Hazard.RAIN -> R.string.slot_heavy
    Hazard.TEMP -> R.string.slot_extreme
    Hazard.AIR -> R.string.slot_air_danger
}

internal data class DepartureSummary(val title: String, val reason: String)

@Composable
internal fun departureSummary(plan: DeparturePlan, zone: ZoneId, now: Long, selected: Int): DepartureSummary {
    val index = plan.pick
    val current = plan.ratings.getOrNull(selected)
    val danger = current?.hazard
    val title: String
    val reason: String
    if (index == null) {
        val missing = plan.ratings.any { it.hazard == null && it.score == null }
        title = stringResource(when {
            plan.stale -> R.string.slot_stale
            missing -> R.string.slot_missing
            else -> R.string.slot_none
        })
        reason = stringResource(when {
            plan.stale -> R.string.slot_refresh
            danger != null -> danger.label()
            missing -> R.string.slot_coverage
            else -> R.string.slot_unfavorable
        })
    } else {
        fun day(t: Long) = time(t,zone,"yyyyMMdd")
        val tomorrow = stringResource(R.string.slot_tomorrow)
        fun hour(t: Long, reference: Long): String {
            val value = time(t,zone,if (time(t,zone,"mm") == "00") "H 'h'" else "H 'h' mm")
            val date = java.time.Instant.ofEpochSecond(t).atZone(zone).toLocalDate()
            val today = java.time.Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
            return when {
                day(t) == day(reference) -> value
                date == today.plusDays(1) -> "$tomorrow $value"
                else -> time(t,zone,"dd/MM HH:mm")
            }
        }
        val single = plan.compatible.first == plan.compatible.last
        val start = hour(plan.start,now)
        title = if (single) stringResource(R.string.slot_start,start)
            else stringResource(R.string.slot_window,start,hour(plan.end,plan.start))
        val detail = stringResource(when {
            plan.dry && plan.calm -> R.string.slot_dry_calm
            plan.dry -> R.string.slot_dry
            plan.calm -> R.string.slot_calm
            else -> R.string.slot_overall
        })
        reason = if (plan.compatible.any { plan.ratings[it].airMissing })
            stringResource(R.string.common_pair,detail,stringResource(R.string.slot_no_air)) else detail
    }
    return DepartureSummary(title,reason)
}

@Composable
internal fun DepartureBanner(plan: DeparturePlan, zone: ZoneId, now: Long, selected: Int, select: (Int) -> Unit) {
    val index = plan.pick
    val current = plan.ratings.getOrNull(selected)
    val danger = current?.hazard
    val red = DepartureGrade.DANGER.color
    val (title,reason) = departureSummary(plan,zone,now,selected)
    val clickable = if (index == null) Modifier else Modifier.clickable { select(index) }
    Row(Modifier.fillMaxWidth().background(Color(0xfff0ebfc),RoundedCornerShape(11.dp))
        .then(clickable).heightIn(min = 50.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.slot_sparkles),null,Modifier.size(18.dp),tint = Purple)
        Column(Modifier.weight(1f)) {
            Text(title,color = Purple,fontWeight = FontWeight.SemiBold,fontSize = 13.sp,lineHeight = 17.sp)
            Text(reason,color = if (danger != null && index == null) red else Muted,fontSize = 12.sp,lineHeight = 16.sp)
        }
        if (index != null) Text(stringResource(if (index == selected) R.string.slot_chosen else R.string.slot_choose),
            color = Purple,fontSize = 13.sp,fontWeight = FontWeight.SemiBold)
    }
    if (danger != null && index != null) Text(stringResource(R.string.slot_warning,stringResource(danger.label())),
        color = red,fontSize = 12.sp,lineHeight = 16.sp,fontWeight = FontWeight.SemiBold)
    else if (index != null && current?.grade() == DepartureGrade.UNKNOWN)
        Caption(stringResource(R.string.slot_coverage))
}

// Une même décision pour le bouton du départ et les trois fiches météo.
internal fun DeparturePlan.blockReason(index: Int): Int? {
    val rating = ratings.getOrNull(index)
    return when {
        stale -> R.string.slot_refresh
        rating?.hazard != null -> R.string.when_blocked
        rating?.score == null -> R.string.when_unknown
        else -> null
    }
}
