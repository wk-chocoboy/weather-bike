package fr.bikeweather

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.roundToInt
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId

private val selectionViolet = Color(0xff6041b8)
private val bubbleShape = RoundedCornerShape(8.dp)

internal data class HourBar(val height: Int?, val color: Color, val detail: String,
                            val lower: Int? = null, val lowerColor: Color = Color.Transparent)

@Composable
internal fun HourlyChart(tag: String, hours: List<Hour>, zone: ZoneId, active: Int,
                         bars: List<HourBar>, maximum: Int, select: (Int) -> Unit) {
    if (active !in bars.indices || bars.size != hours.size) return
    val previous = stringResource(R.string.chart_previous)
    val next = stringResource(R.string.chart_next)
    val description = time(hours[active].time, zone, "dd/MM HH:mm z") + " · " + bars[active].detail
    val change by rememberUpdatedState(select)
    val index by rememberUpdatedState(active)
    Column {
        val center = (active + .5f) / bars.size
        // Mesurer le texte réel pour que la bulle atteigne aussi les bords.
        Layout(content = {
            Text(time(hours[active].time, zone, "HH:mm") + " · " + bars[active].detail,
                Modifier.testTag("$tag-selection").clearAndSetSemantics {
                    contentDescription = description
                    liveRegion = LiveRegionMode.Polite
                    customActions = buildList {
                        if (active > 0) add(CustomAccessibilityAction(previous) { select(active - 1); true })
                        if (active < hours.lastIndex) add(CustomAccessibilityAction(next) { select(active + 1); true })
                    }
                }.background(Color.White, bubbleShape)
                    .border(1.dp, selectionViolet, bubbleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                fontSize = 12.sp, lineHeight = 16.sp, color = Color(0xff432888), fontWeight = FontWeight.SemiBold)
        }, modifier = Modifier.fillMaxWidth()) { children, constraints ->
            val bubble = children.single().measure(constraints.copy(minWidth = 0))
            val width = constraints.maxWidth
            val left = (width * center - bubble.width / 2f).roundToInt().coerceIn(0,width-bubble.width)
            layout(width,bubble.height) { bubble.placeRelative(left,0) }
        }
        Row(Modifier.fillMaxWidth().height(92.dp).drawBehind {
            val x = size.width * center
            val top = size.height - 4.dp.toPx() - barHeight(bars[active], maximum).toPx()
            // Le trait rejoint le contour, même sur une barre de hauteur minimale.
            drawLine(selectionViolet, Offset(x, 0f), Offset(x,top+1.dp.toPx()), 1.dp.toPx())
        }.pointerInput(bars.size) {
            var last = -1
            fun move(x: Float) {
                val i = (x * bars.size / size.width).toInt().coerceIn(bars.indices)
                if (i != last) { last = i; change(i) }
            }
            detectHorizontalDragGestures(onDragStart = { last = index; move(it.x) }) { event, _ ->
                event.consume()
                move(event.position.x)
            }
        }) {
            bars.forEachIndexed { i, bar ->
                val label = time(hours[i].time, zone, "dd/MM HH:mm z") + " · " + bar.detail
                Box(Modifier.weight(1f).fillMaxHeight().testTag("$tag-hour-$i")
                    .semantics { selected = active == i; contentDescription = label }
                    .clickable { select(i) }.padding(horizontal = 1.5.dp, vertical = 4.dp),
                    contentAlignment = Alignment.BottomCenter) {
                    val top = bar.height ?: 0
                    Box(Modifier.fillMaxWidth().height(barHeight(bar,maximum))
                        .clip(CircleShape).background(if (bar.height == null) Color.LightGray else bar.color)
                        .then(if (active == i) Modifier.border(1.dp, selectionViolet, CircleShape) else Modifier),
                        contentAlignment = Alignment.BottomCenter) {
                        if (bar.lower != null && top > 0) Box(Modifier.fillMaxWidth()
                            .fillMaxHeight((bar.lower.toFloat()/top).coerceIn(0f,1f)).background(bar.lowerColor))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            hours.forEachIndexed { i, item ->
                if (i == hours.lastIndex || i % 4 == 0 && hours.lastIndex-i >= 3)
                    Caption(time(item.time, zone, "HH'h'"))
            }
        }
    }
}


private fun barHeight(bar: HourBar, maximum: Int) =
    (6 + 72f * (bar.height ?: 0).coerceIn(0,maximum) / maximum).dp
