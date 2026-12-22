package fr.bikeweather

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
internal fun WeatherCard(title: String, action: String, image: Int,
                         open: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Lavender)
        .clickable(onClickLabel = action, role = Role.Button, onClick = open)) {
        Image(painterResource(image), null,
            Modifier.align(Alignment.BottomEnd).fillMaxWidth(.36f).aspectRatio(210f / 146f))
        Column(Modifier.fillMaxWidth(.64f).padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SectionLabel(title)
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
    WeatherCard(stringResource(R.string.weather_rain_card, h.risk?.let { labelText(R.string.common_percent, it) } ?: labelText(R.string.common_missing)), stringResource(R.string.weather_radar_action), R.drawable.rain_landscape,
        open) {
        val amount = h.mm?.let { stringResource(R.string.weather_amount, it.toString().replace('.', ',')) } ?: stringResource(R.string.weather_amount_missing)
        Caption(stringResource(R.string.weather_rain_period, time(h.time, zone), time(h.time + 3600, zone), amount))
    }
}

@Composable
internal fun WindCard(h: Hour, open: () -> Unit) {
    WeatherCard(stringResource(R.string.weather_wind_card, h.wind ?: labelText(R.string.common_missing)), stringResource(R.string.weather_wind_action), R.drawable.wind_landscape, open) {
        Caption(stringResource(R.string.weather_wind_origin, h.origin(), h.gust ?: labelText(R.string.common_missing)))
    }
}

/** Utilise les séries déjà disponibles et le même départ que la fiche de l’air. */
@Composable
internal fun WindDetail(f: Forecast, h: Hour, close: () -> Unit, select: (Int) -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.weather_wind_title), Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = close) { Text(stringResource(R.string.action_close)) }
                }
                Caption(stringResource(R.string.weather_wind_hint))
                Caption(stringResource(R.string.weather_wind_select))
                WindRow(listOf(stringResource(R.string.weather_hour), stringResource(R.string.weather_origin), stringResource(R.string.weather_wind), stringResource(R.string.weather_gust)), Purple)
                LazyColumn(state = rememberLazyListState(f.hours.indexOf(h))) {
                    itemsIndexed(f.hours) { i, hour ->
                        val date = time(hour.time, f.zone, "EEE dd/MM")
                        if (i == 0 || time(f.hours[i - 1].time, f.zone, "EEE dd/MM") != date) Caption(date)
                        Box(Modifier.fillMaxWidth().background(if (hour == h) WindTint else Color.White,
                            RoundedCornerShape(12.dp)).clickable { select(i); close() }) {
                            WindRow(listOf(time(hour.time, f.zone), hour.origin(),
                                hour.wind?.toString() ?: stringResource(R.string.common_missing), hour.gust?.toString() ?: stringResource(R.string.common_missing)),
                                if (hour == h) WindInk else Ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WindRow(labels: List<String>, ink: Color) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        labels.forEach { Text(it, Modifier.weight(1f).padding(start = 4.dp), color = ink,
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    }
}
