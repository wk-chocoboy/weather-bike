package fr.bikeweather

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RainForecastTest {
    private val t = 1797804900L
    private val area = Area(Place("Bezons",48.92426,2.2128))

    private fun fixture(missing: Boolean = false): JSONArray {
        val times = JSONArray((0..96).map { t + 900L*it })
        val values = JSONArray((0..96).map { if (it == 0) 99.0 else it / 10.0 })
        if (missing) values.put(3, JSONObject.NULL)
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
        assertNull(historyStep(listOf(t,t+600,t+1800)))
        assertEquals(10L, historyStep(listOf(t,t+600,t+1200)))
    }
}
