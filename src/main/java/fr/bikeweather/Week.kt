package fr.bikeweather

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private val weekday = DateTimeFormatter.ofPattern("EEEE", Locale.FRENCH)
private val shortDate = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)

/** Les sept lignes utilisent la même échelle, même quand les températures sont négatives. */
@Composable
internal fun Week(forecast: Forecast, air: AirForecast?, airStatus: String) {
    val days = forecast.days
    val today = Instant.ofEpochSecond(forecast.hours.first().time).atZone(forecast.zone).toLocalDate()
    Text(stringResource(R.string.week_title), fontSize = 23.sp, fontWeight = FontWeight.Bold)
    if (days.isEmpty()) {
        Text(stringResource(R.string.error_week))
        return
    }
    if (days.size < 7) Caption(stringResource(R.string.week_partial, days.size))
    val min = days.mapNotNull { it.low }.minOrNull() ?: 0
    val max = days.mapNotNull { it.high }.maxOrNull() ?: 0
    var expanded by rememberSaveable(today) { mutableStateOf<Long?>(null) }
    if (airStatus.isNotEmpty()) Caption(airStatus)
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Caption(stringResource(R.string.week_day))
            Caption(stringResource(R.string.week_peak))
        }
        days.forEach { day ->
            val id = day.date.toEpochDay()
            val open = expanded == id
            val label = when (day.date) {
                today -> stringResource(R.string.tab_today)
                today.plusDays(1) -> stringResource(R.string.week_tomorrow)
                else -> day.date.format(weekday).replaceFirstChar { it.uppercase() }
            }
            val peak = air?.peak(day.date, forecast.zone)
            val peakTime = peak?.let { time(it.hour.time, forecast.zone) }
            DayRow(day, label, min, max, peak, peakTime, open) { expanded = if (open) null else id }
        }
    }
    Caption(stringResource(R.string.week_air_help))
    Caption(stringResource(R.string.week_values_help))
    Caption(stringResource(R.string.week_details_help))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayRow(day: Day, label: String, min: Int, max: Int, peak: AirPeak?, peakTime: String?, open: Boolean, toggle: () -> Unit) {
    val index = peak?.hour?.index
    val style = airStyle(index)
    val description = weatherDescription(day.code)
    val symbol = when (day.code) {
        0, 1 -> R.drawable.sun
        in 51..99 -> R.drawable.wet
        else -> R.drawable.cloud
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(if (open) Lavender else Color.White)
        .clickable(onClickLabel = if (open) stringResource(R.string.week_hide) else stringResource(R.string.week_show), onClick = toggle)
        .padding(horizontal = 4.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Column(Modifier.weight(0.41f)) {
                Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Caption(day.date.format(shortDate))
            }
            if (day.code != null) Image(painterResource(symbol), description, Modifier.size(23.dp))
            else Spacer(Modifier.size(23.dp))
            Column(Modifier.weight(0.59f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(day.low?.let { stringResource(R.string.common_degree, it) } ?: stringResource(R.string.common_missing), Modifier.width(29.dp), textAlign = TextAlign.End, color = Muted, fontSize = 14.sp)
                    TemperatureBand(day, min, max, Modifier.weight(1f).height(8.dp))
                    Text(day.high?.let { stringResource(R.string.common_degree, it) } ?: stringResource(R.string.common_missing), Modifier.width(29.dp), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                val risk = day.risk?.let { stringResource(R.string.common_percent, it) } ?: stringResource(R.string.common_missing)
                val wind = day.wind?.let { stringResource(R.string.common_speed, it) } ?: stringResource(R.string.common_missing)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Indicator(rainBadge, risk, compact = true, description = stringResource(R.string.week_probability))
                    Indicator(windBadge, wind, compact = true, description = stringResource(R.string.week_max_wind))
                }
            }
            Indicator(airBadge(index), if (peak == null) stringResource(R.string.common_missing) else "$index" + (if (peak.partial) stringResource(R.string.week_partial_marker) else ""),
                compact = true, description = stringResource(R.string.week_air_level, style.label))
            Text(if (open) stringResource(R.string.common_minus) else stringResource(R.string.common_plus), color = Purple, fontSize = 18.sp,
                modifier = Modifier.clearAndSetSemantics {})
        }
        if (open) {
            Spacer(Modifier.height(9.dp))
            val mm = day.mm?.let { String.format(Locale.FRANCE, stringResource(R.string.week_amount), it) } ?: stringResource(R.string.common_missing)
            val gust = day.gust?.let { stringResource(R.string.common_speed, it) } ?: stringResource(R.string.common_missing)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Indicator(airBadge(index), if (index == null) stringResource(R.string.error_air_unavailable)
                    else stringResource(R.string.week_air_detail, style.label, index, peakTime ?: stringResource(R.string.common_missing)))
                if (day.code != null) {
                    Indicator(IndicatorStyle(symbol, Color.White, Purple, Color.Unspecified), description)
                } else {
                    Caption(description)
                }
                Indicator(rainBadge, stringResource(R.string.week_total, mm), compact = true)
                Indicator(windBadge, stringResource(R.string.week_gust, gust), compact = true)
            }
        }
    }
    HorizontalDivider(color = Color(0xffedecf3))
}

@Composable
private fun TemperatureBand(day: Day, min: Int, max: Int, modifier: Modifier) {
    Canvas(modifier) {
        val radius = size.height.coerceAtMost(size.width) / 2
        if (radius <= 0f) return@Canvas
        fun x(value: Int) = if (max == min) center.x else
            radius + (size.width - 2 * radius) * (value - min) / (max - min)
        drawRoundRect(Color(0xffe6e5ef), cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius))
        val low = day.low ?: return@Canvas
        val high = day.high ?: return@Canvas
        if (low > high) return@Canvas
        val start = Offset(x(low), center.y)
        if (low == high) drawCircle(Purple, radius, start)
        else drawLine(Brush.horizontalGradient(listOf(Color(0xff6985ea), Purple, Color(0xffeb7252))),
            start, Offset(x(high), center.y), strokeWidth = radius * 2, cap = StrokeCap.Round)
    }
}
