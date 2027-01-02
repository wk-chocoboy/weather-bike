package fr.bikeweather

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class AirQualityTest : ResourceFixture() {
    private val zone = ZoneId.of("Europe/Paris")

    @Test fun windUnitFollowsMeanSpeed() {
        val h = Hour(0L, 18.0, 18.0, 50, 5, 0, 10, 0, 0.0, 0, daylight = true)
        val bar = weatherBars(listOf(h.copy(wind = 20, gust = 31)), false).single()
        assertEquals("20 km/h · rafales 31", bar.detail)
    }

    @Test fun onlyTheFilterHasFixedYellow() {
        assertEquals(airBadge(48), airFilterBadge)
        for (index in listOf(null, 18, 30, 65, 90, 110)) {
            assertEquals(airFilterBadge.icon, airBadge(index).icon)
            assertNotEquals(airFilterBadge.background, airBadge(index).background)
        }
    }

    @Test fun thresholdsIncludeUpperEndpointAndDoNotClampExtremeValues() {
        assertEquals(listOf(0,0,1,1,2,2,3,3,4,4,5,5),
            listOf(0,20,21,40,41,60,61,80,81,100,101,154).map(::airLevel))
    }

    @Test fun indexAtDepartureIsNotShiftedLikeRain() {
        val raw = """{"hourly":{"time":[0,3600,7200,10800,14400],
            "european_aqi":[null,0,49,-2,112],"pm2_5":[null,0,10.6],
            "european_aqi_pm2_5":[null,0,49],"ozone":[null,0,98],
            "european_aqi_o3":[null,0,40],"european_aqi_no2":[null,0,49]}}"""
        val air = parseAir(raw)
        assertFalse(air.covers(0))
        assertTrue(air.covers(7199))
        assertEquals(0, air.hours.getValue(3600).index)
        val h = air.hours.getValue(7200)
        assertEquals(49, h.index)
        assertEquals("PM₂,₅ · NO₂", h.dominant)
        assertEquals(10.6, h.readings.getValue(Pollutant.FINE).concentration)
        assertNull(h.readings.getValue(Pollutant.SO2).concentration)
        assertFalse(air.covers(10800))
        assertEquals(112, air.hours.getValue(14400).index)
        assertEquals("", air.hours.getValue(14400).dominant)
    }

    @Test(expected = IllegalArgumentException::class)
    fun noIndexDoesNotReplaceValidCache() {
        parseAir("""{"hourly":{"time":[3600],"european_aqi":[null]}}""")
    }

    @Test fun localPeakRespectsBothClockChangesAndPartialDays() {
        for ((date, length) in listOf(LocalDate.of(2026,3,29) to 23, LocalDate.of(2026,10,25) to 25)) {
            val start = date.atStartOfDay(zone).toEpochSecond()
            val hourly = JSONObject()
                .put("time", JSONArray((0..length).map { start + it * 3600 }))
                .put("european_aqi", JSONArray((0..length).map { if (it == length) 95 else if (it in 1..2) 60 else 20 }))
            val air = parseAir(JSONObject().put("hourly", hourly).toString())
            val peak = air.peak(date, zone)!!
            assertFalse(peak.partial)
            assertEquals(start + 3600, peak.hour.time)
            assertEquals(60, peak.hour.index)
            val next = air.peak(date.plusDays(1), zone)!!
            assertTrue(next.partial)
            assertEquals(95, next.hour.index)
            assertNull(air.peak(date.plusDays(2), zone))
        }
    }

    @Test fun urlRequestsEuropeanIndexAndFivePairsInOneCall() {
        val url = airUrl(Place("Bezons", 48.93, 2.21))
        assertTrue(url.contains("timeformat=unixtime&forecast_days=4"))
        assertEquals(setOf("european_aqi","pm2_5","pm10","nitrogen_dioxide","ozone","sulphur_dioxide",
            "european_aqi_pm2_5","european_aqi_pm10","european_aqi_no2","european_aqi_o3","european_aqi_so2"),
            url.substringAfter("hourly=").split(",").toSet())
    }
}
