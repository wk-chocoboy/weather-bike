package fr.bikeweather

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AromeTest {
    private val place = Place("Bezons", 48.92426, 2.2128)
    private val box = AromeBox.around(place)!!
    private val start = 1_797_807_600L
    private fun field(value: Double) = DoubleArray(HD_POINTS) { value }

    @Test fun hourlyHandoffHasNoGapOrRepeatedRain() {
        val hourly = (1..29).associate { start + it * 3600 to field(it.toDouble()) }
        // La sixième heure ne contient que deux quarts disponibles.
        val short = (1..22).associate { start + it * 900 to field(0.1) }
        val model = AromeForecast(box, hourly, short)
        for (minutes in listOf(15, 30, 60)) {
            for (quarter in 0..11) {
                val now = start + quarter * 900
                val frames = model.frames(now, minutes)
                assertTrue(frames.first().start <= now && frames.first().end > now)
                assertTrue(frames.last().end >= now + 86400)
                assertTrue(frames.zipWithNext().all { (a,b) -> a.end == b.start })
                frames.forEach {
                    if (minutes != 60 && it.start < start + 5 * 3600) {
                        assertEquals(minutes * 60L, it.end - it.start)
                        assertEquals(0.1 * (minutes / 15), it.localMm, 1e-6)
                    } else {
                        assertEquals(3600L, it.end - it.start)
                        assertEquals((it.end - start) / 3600.0, it.localMm, 1e-6)
                    }
                }
            }
        }
        assertTrue(model.frames(start + 6 * 3600, 60).isEmpty())
    }

    @Test fun hdStaysAtDepartureWhenZoomChanges() {
        val center = Place("Centre", 48.92, 2.21)
        val frame = AromeFrame(box, start, start + 3600, field(0.0).apply { this[HD_POINTS / 2] = 2.0 })
        val interval = RainInterval(start, start + 3600, List(SIDE * SIDE) { 0.0 }, hd = frame)
        assertEquals(2.0, interval.localMm!!, 0.0)
        for (step in coverageSteps) {
            val pixels = interval.pixels(Area(center, step))
            assertEquals(rainColor(2.0, 60), pixels[pixels.size / 2])
            assertEquals(0, pixels[pixels.size / 2 + IMAGE_SIDE / 3])
        }
        val dry = AromeFrame(box, start, start + 3600, field(0.0))
        val wetOutside = interval.copy(amounts = List(SIDE * SIDE) { 3.0 }, hd = dry)
        val pixels = wetOutside.pixels(Area(center))
        assertEquals(0, pixels[pixels.size / 2])
        assertEquals(rainColor(3.0, 60), pixels[pixels.size / 2 + IMAGE_SIDE / 3])
    }

    @Test fun realGridCoordinatesAndMissingShortData() {
        assertNull(AromeBox.around(Place("Montréal",45.5,-73.6)))
        assertTrue(box.url().contains("meteofrance_arome_france_hd_15min"))
        val key = "precipitation_meteofrance_arome_france_hd"
        val hours = JSONObject().put("time", JSONArray((0..28).map { start + 3600 * it }))
            .put(key, JSONArray((0..28).map { it.toDouble() }))
        val data = JSONArray(List(HD_POINTS) { i ->
            JSONObject().put("latitude", 49.0 - i / 25 * 0.01)
                .put("longitude", 2.09 + i % 25 * 0.01)
                .put("hourly_units", JSONObject().put(key, "mm"))
                .put("hourly", hours)
        })
        val frames = box.parse(data.toString()).frames(start, 15)
        assertEquals(24, frames.size)
        assertEquals(1.0, frames.first().localMm, 0.0)
        hours.getJSONArray(key).put(5, JSONObject.NULL)
        assertTrue(box.parse(data.toString()).frames(start, 60).isEmpty())
        data.getJSONObject(0).put("latitude", 49.01)
        assertTrue(runCatching { box.parse(data.toString()) }.isFailure)
    }
}
