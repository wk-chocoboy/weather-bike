package fr.bikeweather

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RainForecastTest {
    private val t = 1797804900L
    private val area = Area(Place("Bezons",48.92426,2.2128))

    private fun fixture(missing: Boolean = false): JSONArray {
        val times = JSONArray((-6..100).map { t + 900L*it })
        val values = JSONArray((-6..100).map { if (it <= 0) 99.0 else it / 10.0 })
        if (missing) values.put(9, JSONObject.NULL)
        return JSONArray(List(SIDE*SIDE) { id ->
            JSONObject().put("location_id",id)
                .put("minutely_15_units",JSONObject().put("precipitation","mm"))
                .put("minutely_15",JSONObject().put("time",times).put("precipitation",values))
        })
    }

    @Test fun upcomingIntervalsExcludePreviousRain() {
        val grid = parseGrid(fixture().toString(),area,t+123)
        for (minutes in listOf(15,30,60)) {
            val frames = grid.intervals(minutes)
            assertEquals(1440/minutes,frames.size)
            assertEquals(t, frames.first().start)
            assertEquals(t+86400, frames.last().end)
            assertTrue(frames.zipWithNext().all { (a,b) -> a.end == b.start })
        }
        assertEquals(0.1,grid.intervals(15).first().localMm!!,1e-6)
        assertEquals(0.3,grid.intervals(30).first().localMm!!,1e-6)
        assertEquals(1.0,grid.intervals(60).first().localMm!!,1e-6)
    }

    @Test fun nearRadarUsesOnlyRealQuartersOrRegionalFallback() {
        val grid = parseGrid(fixture().toString(), area, t + 899)
        val model = AromeForecast(AromeBox.around(area.place)!!,
            mapOf(t + 3600 to DoubleArray(HD_POINTS) { 12.0 }),
            mapOf(t + 900 to DoubleArray(HD_POINTS) { 1.5 }))
        val near = grid.nearRadar(model).drop(1)
        assertEquals(6, near.size)
        assertEquals(1.5, near.first().localMm!!, 0.0001)
        assertNull(near[1].hd)
        assertEquals(0.2, near[1].localMm!!, 0.0001)
        assertEquals(0.4, near[3].localMm!!, 0.0001)
        assertTrue(near.all { it.end - it.start == 900L })
        assertTrue(near.last().end >= t + 899 + 3600)
    }

    @Test fun hourlyRadarCoversPreviousAndLastHourAtEveryQuarter() {
        for (q in 0..3) {
            val hour = t / 3600 * 3600
            val start = hour + q * 900L
            val data = fixture()
            val stamps = JSONArray((-6..100).map { start + 900L * it })
            for (i in 0 until data.length()) data.getJSONObject(i).getJSONObject("minutely_15").put("time", stamps)
            val grid = parseGrid(data.toString(), area, start + 899)
            val hourly = grid.dayRadar(null)
            assertEquals(26, hourly.size)
            assertEquals(hour - 3600, hourly.first().start)
            assertEquals(396.0, hourly.first().localMm!!, 0.001)
            assertEquals(hour + 86400, hourly.last().start)
            assertTrue(hourly.all { it.localMm != null && it.end-it.start == 3600L })
            val hd = AromeForecast(AromeBox.around(area.place)!!,
                mapOf(hour + 25*3600 to DoubleArray(HD_POINTS) { 2.5 }), emptyMap())
            assertEquals(2.5, grid.dayRadar(hd).last().localMm!!, 0.001)
        }
    }

    @Test fun missingIsNotDry() {
        val grid = parseGrid(fixture(true).toString(),area,t)
        assertNull(grid.intervals(60).first().localMm)
        assertNotNull(grid.intervals(30).first().localMm)
        assertNotEquals(rainColor(null,15), rainColor(0.0,15))
        assertEquals(rainColor(0.75,15), rainColor(3.0,60))
    }

    @Test fun gridIsBoundToPlaceAndQuarterHour() {
        val grid = parseGrid(fixture().toString(),area,t)
        assertTrue(grid.isCurrent(area.place,t+899))
        assertFalse(grid.isCurrent(area.place,t+900))
        assertFalse(grid.isCurrent(area.place.copy(lon=3.0),t))
        assertEquals(area.place.lat, area.lat(4.0),0.00001)
        assertEquals(area.place.lon, area.lon(4.0),0.00001)
        assertTrue(area.lat(0.0)>area.lat(8.0) && area.lon(0.0)<area.lon(8.0))
    }

    @Test fun noSilentMisalignment() {
        val data = fixture()
        assertTrue(runCatching { parseGrid(data.toString(),area,t+900) }.isFailure)
        data.getJSONObject(2).put("location_id",5)
        assertTrue(runCatching { parseGrid(data.toString(),area,t) }.isFailure)
    }

    private fun image(amount: (Int) -> Double?) =
        RainInterval(t, t + 900, List(SIDE * SIDE, amount)).pixels()

    @Test fun noGridOnDryOrUniformFrames() {
        assertTrue(image { 0.0 }.all { it == 0 })
        val wet = image { 0.25 }
        val center = wet.size / 2
        for (i in -IMAGE_SIDE / 3..IMAGE_SIDE / 3) {
            assertEquals(rainColor(1.0, 60), wet[center + i])
            assertEquals(rainColor(1.0, 60), wet[center + IMAGE_SIDE * i])
        }
        assertEquals(0, wet[IMAGE_SIDE / 2] ushr 24)
        assertEquals(rainColor(null, 15), image { null }[center])
    }

    @Test fun rainBandsKeepNorthWestOrientation() {
        val wet = image { if (it == 2 * SIDE + 2) 0.5 else 0.0 }
        val x = (2.5 * IMAGE_SIDE / SIDE).toInt()
        val peak = x * IMAGE_SIDE + x
        val line = (0..2 * IMAGE_SIDE / SIDE).map { wet[peak + it] ushr 24 }
        assertTrue(line.first() > 0 && line.last() == 0)
        assertTrue(line.zipWithNext().all { (a,b) -> a >= b })
        assertTrue(line.distinct().size >= 4)
        assertEquals(rainColor(0.35, 60), rainColor(0.50, 60))
        assertNotEquals(rainColor(0.10, 60), rainColor(0.35, 60))
        assertEquals(0, wet[wet.lastIndex - peak])
        assertEquals(wet[peak + 10], wet[peak + 10 * IMAGE_SIDE])
    }

    @Test fun cloudsInterpolateAcrossTheHourAndDoNotChangeRain() {
        val start = t / 3600 * 3600
        val data = fixture()
        val hourly = JSONObject()
            .put("time", JSONArray((0..25).map { start + it * 3600L }))
            .put("cloud_cover", JSONArray((0..25).map { it * 4 }))
        for (i in 0 until data.length()) data.getJSONObject(i).put("hourly", hourly)
        val grid = parseGrid(data.toString(), area, t)
        val frame = grid.intervals(15).first()
        assertEquals((t - start + 450) / 900.0, frame.clouds.first()!!, 1e-6)
        assertEquals(0.1, frame.localMm!!, 1e-6)
        assertEquals((t - start) / 900.0 + 94, grid.intervals(60).last().clouds.last()!!, 1e-6)
        val dry = frame.copy(amounts = List(SIDE * SIDE) { 0.0 })
        val overcast = List(SIDE * SIDE) { 100.0 }
        val index = IMAGE_SIDE * IMAGE_SIDE / 2
        assertNotEquals(dry.pixels()[index], dry.copy(clouds = overcast).pixels()[index])
        assertEquals(frame.pixels()[index], frame.copy(clouds = overcast).pixels()[index])
    }

    @Test fun zoomKeepsTheSameCenterAndExpandsCoverage() {
        val place = area.place
        for (step in coverageSteps) {
            val current = Area(place, step)
            assertEquals(place.lat, current.lat(4.0), 1e-8)
            assertEquals(place.lon, current.lon(4.0), 1e-8)
            assertTrue(current.covers(current.lat(0.2), current.lon(7.8), current.lat(7.8), current.lon(0.2)))
            assertFalse(current.covers(current.lat(-1.0), current.lon(7.8), current.lat(7.8), current.lon(0.2)))
            assertTrue(current.url().contains("hourly=cloud_cover"))
        }
        assertFalse(area.covers(49.2, 2.5, 48.6, 1.9))
        assertTrue(Area(place, 12).covers(49.2, 2.5, 48.6, 1.9))
    }
}
