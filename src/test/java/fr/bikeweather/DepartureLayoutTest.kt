package fr.bikeweather

import org.junit.Assert.*
import org.junit.Test

class DepartureLayoutTest {
    @Test fun flushEdgesAndWholeSlotsAcrossScreenSizesAndFontScales() {
        for (dp in listOf(320, 360, 375, 390, 430)) for (scale in listOf(1f, 1.3f, 2f)) {
            val width = ((dp - 36) * 2.625f).toInt()
            val layout = DepartureLayout(width, 24, 58 * 2.625f * scale)
            with(layout) {
                for (i in 0..23) {
                    val focus = start + shift(i, 0f)
                    val first = (i - slots / 2).coerceIn(0, 24 - slots)
                    val left = focus - (i - first) * slot
                    assertTrue(left in 0 until slots)
                    assertTrue(width - left - slots * slot in 0 until slots)
                    if (i == 0) assertEquals(left, focus)
                    if (i == 23) assertEquals(left + slots * slot, focus + slot)
                    if (i < 23) assertEquals(shift(i, .5f), shift(i + 1, -.5f))
                }
            }
        }
    }

    @Test fun fixedInMiddleAndNoFictitiousHoursForPartialForecasts() {
        val full = DepartureLayout(320, 24, 58f)
        assertEquals(5, full.slots)
        assertEquals(0, full.shift(7, .45f))
        val partial = DepartureLayout(315, 2, 58f)
        assertEquals(2, partial.slots)
        assertEquals(partial.slot, partial.shift(1, 0f) - partial.shift(0, 0f))
    }
}
