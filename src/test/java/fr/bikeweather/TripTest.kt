package fr.bikeweather

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

class TripTest : ResourceFixture() {
    private val zone = ZoneId.of("Europe/Paris")
    private val base = Instant.parse("2026-12-21T07:00:00Z").epochSecond
    private val line = listOf(Place("A", 0.0, 0.0), Place("B", 0.0, 0.1))
    private val route = CycleRoute(12000.0, line)
    private fun hour(t: Long = base, temp: Double = 18.0, rain: Int = 0) =
        Hour(t, temp, temp, 65, 12, 180, 22, rain, 0.0, 1)
    private fun at(h: Hour) = Forecast(zone, listOf(h))

    @Test fun geocodingKeepsStreetAndGeoJsonOrder() {
        val feature = """{"geometry":{"coordinates":[2.23,48.91]},"properties":{"label":"Rue de Paris, Bezons"}}"""
        val response = """{"features":[{},$feature,$feature]}"""
        assertEquals(listOf(Place("Rue de Paris, Bezons", 48.91, 2.23)), addresses(response))
        assertTrue(addresses("""{"features":[]}""").isEmpty())
    }

    @Test fun halfDistanceIsOnTheRouteNotTheMiddleVertexOrTheStraightLine() {
        val raw = """{"features":[{"properties":{"summary":{"distance":12000}},
            "geometry":{"type":"LineString","coordinates":[[0,0],[0,0],[0.001,0],[0.03,0],[0.03,0.01]]}}]}"""
        val path = parseRoute(raw)
        assertEquals(12000.0, path.metres, 0.0)
        assertEquals(0.02, path.points[1].lon, 0.000001)
        assertEquals(0.0, path.points[1].lat, 0.000001)
        assertEquals(0.01, path.points[2].lat, 0.000001)
    }

    @Test fun invalidRoutesAreRejected() {
        assertTrue(runCatching { parseRoute("""{"features":[]}""") }.isFailure)
        assertThrows(IllegalArgumentException::class.java) { CycleRoute(10.0, listOf(line.first(), line.first())) }
        assertThrows(IllegalArgumentException::class.java) { CycleRoute(0.0, line) }
    }

    @Test fun arrivalAndPackingChangeWithSpeedAndNotTheHomeDuration() {
        val f = listOf(at(hour()), at(hour()), Forecast(zone, listOf(hour(), hour(base + 3600, 10.0, 80))))
        val home = Ride()
        val fast = planTrip(route, f, base, home)
        assertEquals(listOf(0L, 18L, 36L), fast.stops.map { (it.instant - base) / 60 })
        assertFalse(Gear.RAIN in fast.advice!!.pack)
        val slow = planTrip(route, f, base, home.copy(speed = 10))
        assertEquals(72, slow.ride.minutes)
        assertEquals(30, home.minutes)
        assertTrue(Gear.RAIN in slow.advice!!.pack)
        assertFalse(Gear.RAIN in slow.advice.wear)
        assertEquals(37, rideMinutes(12000.1, 20))
    }

    @Test fun rainAtTheMiddleCountsEvenInTheSameHour() {
        val plan = planTrip(route, listOf(at(hour()), at(hour(rain = 75)), at(hour())), base, Ride())
        assertTrue(Gear.RAIN in plan.advice!!.pack)
        assertEquals(75, plan.stops[1].hour?.risk)
    }

    @Test fun exactMidnightAndMissingData() {
        val start = Instant.parse("2026-12-21T22:00:00Z").epochSecond
        val arrival = start + 3600
        val data = listOf(at(hour(start)), null, at(hour(arrival, 4.0, 90)))
        val plan = planTrip(route, data, start + 24*60, Ride())
        assertEquals(arrival, plan.stops.last().instant)
        assertEquals("22/12 00:00", time(arrival, zone, "dd/MM HH:mm"))
        assertNull(plan.stops[1].hour)
        assertTrue(plan.advice!!.reason.contains("partielles"))
        assertTrue(Gear.RAIN in plan.advice.pack)
    }

    @Test fun lastDepartureUsesHoursBeyondThePickerAndTimedRain() {
        val stamps = (0..28).map { base + it * 3600 }
        val point = JSONObject().put("timezone", "Europe/Paris").put("hourly", JSONObject()
            .put("time", JSONArray(stamps)).put("temperature_2m", JSONArray(List(29) { 12 }))
            .put("precipitation_probability", JSONArray(List(29) { if (it == 25) 90 else 0 })))
        val response = JSONArray().put(point).put(JSONObject.NULL).put(point).toString()
        val data = parseTripWeather(response, base, 28)
        val plan = planTrip(route, data, stamps[23], Ride(speed = 10))
        assertEquals(90, plan.stops[2].hour?.risk)
        assertTrue(Gear.RAIN in plan.advice!!.pack)
        assertNull(plan.stops[1].hour)
        assertEquals(24, parseForecast(point.toString(), base).hours.size)
    }

    @Test fun quotaAndAccessRefusalAreDistinct() {
        val denied = routingError(Unavailable(403))
        val quota = routingError(Unavailable(429))
        assertEquals(labelText(R.string.error_route_denied), denied)
        assertEquals(labelText(R.string.error_route_quota), quota)
        assertNotEquals(denied, quota)
        assertFalse(denied.contains("App Check"))
    }

    @Test fun tripPeaksFollowIndependentWeatherAndAirAtPassageTimes() {
        val series = parseTripAir("""[
            {"hourly":{"time":[$base,${base+3600}],"european_aqi":[32,99]}},
            {"hourly":{"time":[$base,${base+3600}],"european_aqi":[45,81]}},
            {"hourly":{"time":[$base,${base+3600}],"european_aqi":[41,51]}}
        ]""")
        val arrival = hour(base+3600, rain=75).copy(gust=40)
        val f = listOf(at(hour().copy(wind=27)), at(hour(rain=60)), Forecast(zone, listOf(hour(), arrival)))
        val early = planTrip(route, f, base, Ride(), series)
        assertEquals(45, early.aqi)
        val later = planTrip(route, f, base + 1800, Ride(), series)
        assertEquals(listOf(32,45,51), later.stops.map { it.aqi })
        assertEquals(51, later.aqi)
        assertEquals(75, later.rain)
        assertEquals(27, later.wind)
        assertEquals(40, later.gust)
        assertFalse(later.partial)
    }

    @Test fun missingAirDoesNotBlockOutfitOrInventZeros() {
        val partial = parseTripAir("""[{},{"hourly":{"time":[$base],"european_aqi":[0]}},{}]""")
        val f = List(3) { at(hour()) }
        val absent = planTrip(route, f, base, Ride())
        val some = planTrip(route, f, base, Ride(), partial)
        assertTrue(some.partial && absent.partial)
        assertEquals(listOf(null, 0, null), some.stops.map { it.aqi })
        assertNull(absent.aqi)
        assertEquals(0, some.aqi)
        assertNotNull(some.advice)
        assertEquals(absent.advice, some.advice)
    }
}
