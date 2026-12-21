package fr.bikeweather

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
    Text("Tendance sur 7 jours", fontSize = 23.sp, fontWeight = FontWeight.Bold)
    if (days.isEmpty()) {
        Text("Tendance indisponible. Actualise la météo pour réessayer.")
        return
    }
    if (days.size < 7) Caption("Prévisions partielles · ${days.size} / 7 jours")
    val min = days.mapNotNull { it.low }.minOrNull() ?: 0
    val max = days.mapNotNull { it.high }.maxOrNull() ?: 0
    var expanded by rememberSaveable(today) { mutableStateOf<Long?>(null) }
    if (airStatus.isNotEmpty()) Caption(airStatus)
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Caption("Journée")
            Caption("Air · pic AQI")
        }
        days.forEach { day ->
            val id = day.date.toEpochDay()
            val open = expanded == id
            val label = when (day.date) {
                today -> "Aujourd’hui"
                today.plusDays(1) -> "Demain"
                else -> day.date.format(weekday).replaceFirstChar { it.uppercase() }
            }
            val peak = air?.peak(day.date, forecast.zone)
            val peakTime = peak?.let { time(it.hour.time, forecast.zone) }
            DayRow(day, label, min, max, peak, peakTime, open) { expanded = if (open) null else id }
        }
    }
    Caption("Air · pic de l’indice européen par jour sur 4 jours au plus. Un tiret indique une prévision indisponible, un astérisque une journée incomplète.")
    Caption("Mini et maxi en °C. Risque de précipitations et vitesse du vent au plus fort de la journée.")
    Caption("Touche une journée pour voir le cumul et les rafales. Les prévisions lointaines sont plus incertaines.")
}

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
        .clickable(onClickLabel = if (open) "Masquer les détails" else "Afficher les détails", onClick = toggle)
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
                    Text(day.low?.let { "$it°" } ?: "—", Modifier.width(29.dp), textAlign = TextAlign.End, color = Muted, fontSize = 14.sp)
                    TemperatureBand(day, min, max, Modifier.weight(1f).height(8.dp))
                    Text(day.high?.let { "$it°" } ?: "—", Modifier.width(29.dp), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                val risk = day.risk?.let { "$it %" } ?: "—"
                val wind = day.wind?.let { "$it km/h" } ?: "—"
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(painterResource(R.drawable.drop), "Risque de précipitations", Modifier.size(13.dp), tint = Purple)
                    Text(risk, fontSize = 12.sp, lineHeight = 16.sp, color = Muted)
                    Spacer(Modifier.weight(1f))
                    Icon(painterResource(R.drawable.wind), "Vent maximal", Modifier.size(13.dp), tint = Muted)
                    Text(wind, fontSize = 12.sp, lineHeight = 16.sp, color = Muted)
                }
            }
            Text(if (index != null) "$index" + (if (peak.partial) "*" else "") else "—",
                Modifier.background(style.background, RoundedCornerShape(10.dp))
                    .padding(horizontal = 7.dp, vertical = 5.dp).semantics {
                        contentDescription = "Pic AQI ${index ?: "indisponible"} · ${style.label}"
                    }, color = style.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(if (open) "−" else "+", color = Purple, fontSize = 18.sp,
                modifier = Modifier.clearAndSetSemantics {})
        }
        if (open) {
            Spacer(Modifier.height(9.dp))
            Text(if (index == null) "Qualité de l’air indisponible"
                else "Air · ${style.label} · pic de $index à $peakTime",
                color = style.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(description, color = Purple, fontWeight = FontWeight.SemiBold)
            val mm = day.mm?.let { String.format(Locale.FRANCE, "%.1f mm", it) } ?: "—"
            val gust = day.gust?.let { "$it km/h" } ?: "—"
            Caption("Cumul $mm  ·  Rafales max. $gust")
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
