package fr.bikeweather

import org.junit.Assert.*
import org.junit.Test

class NowcastTest {
    private val t = 1797809400L
    private val place = Place("Bezons", 48.92426, 2.2128)
    private val patch = RadarPatch(place)
    private val history = (-12..0).map { Frame(t + 600L * it, "https://example.org/{z}/{x}/{y}") }
    private val forecast = (0..5).map { RainInterval(t + it * 900, t + (it+1) * 900, emptyList()) }

    @Test fun oneHourOnEachSideWithRealModelIntervals() {
        val steps = twoHours(t, history, t, forecast)
        assertEquals(7, steps.filterIsInstance<RadarStep.Observed>().size)
        assertEquals(t - 3600, steps.first().time)
        assertEquals(t + 3600, steps.last().time)
        assertEquals(listOf(10,20), steps.filterIsInstance<RadarStep.Projected>().map { it.minutes })
        assertEquals(listOf(1,2,3), steps.filterIsInstance<RadarStep.Model>().map { it.index })
        assertTrue(steps.zipWithNext().all { (a,b) -> a.time < b.time })
        assertThrows(IllegalArgumentException::class.java) { RadarStep.Projected(history.last(), 30) }
    }

    @Test fun delayConsumesProjectionTimeAndOldMotionIsDiscarded() {
        val steps = twoHours(t + 730, history, t, forecast)
        assertEquals(listOf(t+1200), steps.filterIsInstance<RadarStep.Projected>().map { it.time })
        assertEquals(t + 730 + 3600, steps.last().time)
        for (elapsed in listOf(1200L, 3000L, 4000L)) {
            assertFalse(twoHours(t + elapsed, history, t, forecast).any { it is RadarStep.Projected })
        }
        assertFalse(twoHours(t, history, t-600, forecast).any { it is RadarStep.Projected })
    }

    @Test fun independentSources() {
        assertTrue(twoHours(t, history, null, emptyList()).all { it is RadarStep.Observed })
        val modelOnly = twoHours(t, emptyList(), null, forecast)
        assertEquals(4, modelOnly.size)
        assertTrue(modelOnly.all { it is RadarStep.Model })
        assertTrue(twoHours(t, emptyList(), null, emptyList()).isEmpty())
    }

    @Test fun seamThroughBezonsAndMercatorOrientation() {
        val urls = mutableListOf<String>()
        val pixels = patch.read(history.last()) { url ->
            urls += url
            IntArray(512 * 512) { url.substringAfterLast('/').toInt() * 512 + it / 512 }
        }
        assertEquals(listOf("https://example.org/7/64/43", "https://example.org/7/64/44"), urls)
        for (y in 1 until PATCH) assertEquals(1, pixels[y*PATCH] - pixels[(y-1)*PATCH])
        assertTrue(patch.lat(0) > patch.lat(PATCH))
        assertTrue(patch.lon(0) < patch.lon(PATCH))
        assertEquals(place.lat, patch.lat(PATCH/2), 0.006)
        assertEquals(place.lon, patch.lon(PATCH/2), 0.006)
    }

    @Test fun trackEchoAndRejectEmptyOrUniformFields() {
        fun echo(dx: Int, dy: Int) = IntArray(PATCH * PATCH) { i ->
            if (i % PATCH - dx in 68..99 && i / PATCH - dy in 89..110) -1 else 0
        }
        val a = echo(0,0)
        assertEquals(Motion(5,16), patch.motion(a, echo(5,16)))
        assertEquals(Motion(-7,-3), patch.motion(a, echo(-7,-3)))
        assertNull(patch.motion(a, IntArray(a.size)))
        assertNull(patch.motion(IntArray(a.size) { -1 }, a))
        assertNull(patch.motion(a, echo(50,0)))
    }
}
