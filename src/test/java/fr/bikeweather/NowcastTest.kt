package fr.bikeweather

import org.junit.Assert.*
import org.junit.Test

class NowcastTest : ResourceFixture() {
    private val t = 1797809400L
    private val place = Place("Bezons", 48.92426, 2.2128)
    private val patch = RadarPatch(place)
    private val history = (-12..0).map { Frame(t + 600L * it, "https://example.org/{z}/{x}/{y}") }
    private val forecast = (0..5).map { RainInterval(t + it * 900, t + (it+1) * 900, emptyList()) }

    @Test fun fixedTicksIncludeExactlyOnePreviousSlotAndBothEndpoints() {
        val center = t + 7 * 60
        val quarters = listOf(RainInterval(t-900,t,emptyList())) + forecast
        val hours = (-1..24).map { RainInterval(t + it * 3600, t + (it+1) * 3600, emptyList()) }
        for ((view, seconds, count) in listOf(Triple(RadarWindow.HALF_HOUR, 300, 8),
            Triple(RadarWindow.HOUR, 600, 8), Triple(RadarWindow.DAY, 3600, 26))) {
            val steps = view.timeline(center, history, t, if (seconds == 3600) hours else quarters)
            assertEquals((-1..count-2).map { center + it * seconds }, steps.map { it?.time })
            assertEquals(center, steps[RadarWindow.NOW]?.time)
            assertTrue(steps.first() is RadarStep.Model)
            if (view == RadarWindow.DAY) assertTrue(steps.all { it is RadarStep.Model })
        }
    }

    @Test fun playbackStartsAtNowThenLoopsFromTheFirstTick() {
        for (window in RadarWindow.entries) {
            val cycle = generateSequence(RadarWindow.NOW) { window.next(it) }
                .take(2 * (window.lastIndex + 1) + 1).toList()
            val expected = (1..window.lastIndex).toList() + (0..window.lastIndex) + listOf(0, 1)
            assertEquals(window.label, expected, cycle)
            assertEquals(t - window.minutes * 60L, window.timeAt(t, window.next(window.lastIndex)))
        }
    }

    @Test fun delayedObservationNeverProjectsBeyondTwentyMinutes() {
        val center = t + 7 * 60
        val steps = RadarWindow.HALF_HOUR.timeline(center, history, t, forecast)
        assertTrue(steps.first() is RadarStep.Model)
        assertEquals(listOf(7,12,17), steps.filterIsInstance<RadarStep.Projected>().map { it.minutes })
        val hour = RadarWindow.HOUR.timeline(center, history, t, forecast)
        assertEquals(listOf(7,17), hour.filterIsInstance<RadarStep.Projected>().map { it.minutes })
        assertTrue(RadarWindow.HOUR.timeline(t + 1260, history, t, forecast).none { it is RadarStep.Projected })
        assertTrue(RadarWindow.HOUR.timeline(t, history, t-600, forecast).none { it is RadarStep.Projected })
        assertThrows(IllegalArgumentException::class.java) { RadarStep.Projected(history.last(), 30) }
    }

    @Test fun missingSourcesCannotShiftTheCurrentSlotOrInventObservations() {
        val steps = RadarWindow.HOUR.timeline(t, history, t, emptyList())
        assertEquals(t-600, (steps[0] as RadarStep.Observed).frame.time)
        assertEquals(t, (steps[1] as RadarStep.Observed).frame.time)
        assertEquals(listOf(10,20), steps.filterIsInstance<RadarStep.Projected>().map { it.minutes })
        assertNull(steps[4])
        val modelOnly = RadarWindow.HALF_HOUR.timeline(t, emptyList(), null, forecast)
        assertNull(modelOnly.first())
        assertEquals(7, modelOnly.filterIsInstance<RadarStep.Model>().size)
        assertTrue(RadarWindow.HOUR.timeline(t, emptyList(), null, emptyList()).all { it == null })
    }

    @Test fun halfHourBlendsAdjacentQuartersWithoutFillingMissingValues() {
        val box = AromeBox.around(place)!!
        val quarters = forecast.mapIndexed { i, q ->
            q.copy(amounts = listOf(i * 2.0, if (i == 0) null else 0.0),
                clouds = listOf(i * 10.0), hd = AromeFrame(box, q.start, q.end, DoubleArray(HD_POINTS) { i * 4.0 }))
        }
        val models = RadarWindow.HALF_HOUR.timeline(t, emptyList(), null, quarters).filterIsInstance<RadarStep.Model>()
        assertEquals(7, models.size)
        val middle = models[3].estimate(quarters)
        assertEquals(listOf(1.0, null), middle.amounts)
        assertEquals(5.0, middle.clouds.first()!!, 0.001)
        assertEquals(2.0, middle.localMm!!, 0.001)
        assertEquals(4.0, quarters[1].localMm!!, 0.001)
        assertEquals(0.0, models.first().estimate(quarters).localMm!!, 0.001)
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

    @Test fun resumeAfterThirtyMinutesDiscardsOldPairAndUsesNewImagesWithCachedGrid() {
        val center = t + 1800
        assertNull(motionPair(history, center))
        assertNull(motionPair(history, t + 1200))
        val newer = history + Frame(center - 600, "new") + Frame(center, "latest")
        assertNull(motionPair(history + newer.last(), center))
        val pair = motionPair(newer, center)!!
        assertEquals(center - 600, pair.first.time)
        assertEquals(center, pair.second.time)
        val window = RadarWindow.HALF_HOUR
        val old = window.timeline(center, history, t, forecast)
        assertTrue(old.all { it is RadarStep.Model })
        val fresh = window.timeline(center, newer, pair.second.time, forecast)
        assertTrue(fresh[RadarWindow.NOW] is RadarStep.Observed)
        assertEquals(listOf(5, 10, 15, 20), fresh.filterIsInstance<RadarStep.Projected>().map { it.minutes })
        assertTrue(fresh.takeLast(2).all { it is RadarStep.Model })
        assertFalse(window.timeline(center, newer, null, forecast).any { it is RadarStep.Projected })
    }

    @Test fun modelUsesTheLegendHuesForBothTimeSteps() {
        rainBands.forEachIndexed { i, rate ->
            val hue = rainColors[i].toInt() and 0xffffff
            assertEquals(hue, rainColor(rate, 60) and 0xffffff)
            assertEquals(hue, rainColor(rate / 4, 15) and 0xffffff)
        }
    }

    @Test fun opaqueRadarCanTrackContrastingRainButNotFlatTones() {
        fun echo(shift: Int) = IntArray(PATCH * PATCH) { i ->
            if (i % PATCH - shift in 72..119 && i / PATCH in 90..110) 0xff005588.toInt()
            else 0xff88ddee.toInt()
        }
        assertEquals(Motion(6, 0), patch.motion(echo(0), echo(6)))
        assertNull(patch.motion(echo(0), IntArray(PATCH * PATCH) { 0xff88ddee.toInt() }))
    }
}
