package fr.bikeweather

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
private val compass = "N NNE NE ENE E ESE SE SSE S SSO SO OSO O ONO NO NNO".split(" ")
private fun Hour.origin() = direction?.let { compass[(it / 22.5).roundToInt().mod(16)] } ?: "—"

/** L’action occupe toute la carte. La zone de texte reste séparée du paysage. */
@Composable
internal fun WeatherCard(title: String, action: String, image: Int, background: Color, ink: Color,
                         open: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(background)
        .clickable(onClickLabel = action, role = Role.Button, onClick = open)) {
        Image(painterResource(image), null,
            Modifier.align(Alignment.BottomEnd).fillMaxWidth(.36f).aspectRatio(210f / 146f))
        Column(Modifier.fillMaxWidth(.64f).padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
            content()
            Text(action, color = ink, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(32.dp)
            .background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Text("›", color = ink, fontSize = 24.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun RainCard(h: Hour, zone: ZoneId, open: () -> Unit) {
    WeatherCard("Pluie · ${h.risk?.let { "$it %" } ?: "—"}", "Voir le radar", R.drawable.rain_landscape,
        Lavender, Purple, open) {
        Caption("${time(h.time, zone)} – ${time(h.time + 3600, zone)}")
        Caption(h.mm?.let { "${it.toString().replace('.', ',')} mm" } ?: "Cumul inconnu")
    }
}

@Composable
internal fun WindCard(h: Hour, open: () -> Unit) {
    WeatherCard("Vent · ${h.origin()}", "Voir le vent sur 24 h", R.drawable.wind_landscape,
        WindTint, WindInk, open) {
        Text("${h.wind ?: "—"} km/h", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Caption("Rafales · ${h.gust ?: "—"} km/h")
    }
}

/** Utilise les séries déjà disponibles et le même départ que la fiche de l’air. */
@Composable
internal fun WindDetail(f: Forecast, h: Hour, close: () -> Unit, select: (Int) -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Vent et rafales", Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = close) { Text("Fermer") }
                }
                Caption("Vitesses en km/h · Direction d’origine du vent")
                Caption("Touche une heure pour modifier ton départ.")
                WindRow(listOf("Heure", "Origine", "Vent", "Rafales"), Purple)
                LazyColumn(state = rememberLazyListState(f.hours.indexOf(h))) {
                    itemsIndexed(f.hours) { i, hour ->
                        val date = time(hour.time, f.zone, "EEE dd/MM")
                        if (i == 0 || time(f.hours[i - 1].time, f.zone, "EEE dd/MM") != date) Caption(date)
                        Box(Modifier.fillMaxWidth().background(if (hour == h) WindTint else Color.White,
                            RoundedCornerShape(12.dp)).clickable { select(i); close() }) {
                            WindRow(listOf(time(hour.time, f.zone), hour.origin(),
                                hour.wind?.toString() ?: "—", hour.gust?.toString() ?: "—"),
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
