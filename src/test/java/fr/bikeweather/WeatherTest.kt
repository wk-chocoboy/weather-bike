package fr.bikeweather

import fr.bikeweather.Gear.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.math.hypot

class WeatherTest : ResourceFixture() {
    private val t = Instant.parse("2026-03-29T00:00:00Z").epochSecond
    private val h = Hour(t, 8.0, 5.0, 80, 17, 120, 27, 5, 0.0, 1)
    private fun advice(hour: Hour, ride: Ride = Ride()) = recommend(hour, ride)!!
    private fun data(start: Long = t) = JSONObject().put("timezone","Europe/Paris")
        .put("hourly", JSONObject()
            .put("time", JSONArray((0..25).map { start+it*3600 }))
            .put("temperature_2m", JSONArray((0..25).toList()))
            .put("precipitation_probability", JSONArray("[10,20,90,null]"))
            .put("precipitation", JSONArray("[1.2,0.0,5.0]"))
            .put("wind_gusts_10m", JSONArray("[60,18,24]")))

    @Test fun cloudsFollowDeparture() {
        val raw = data()
        raw.getJSONObject("hourly").put("cloud_cover", JSONArray("[6,82]"))
        val f = parseForecast(raw.toString(), t+1200)
        val scenes = f.hours.take(2).map { it.scene(f.outfit(it, Ride(), t+1200)!!.wear) }
        assertEquals(0, scenes[0].sky)
        assertEquals(82, f.hours[1].clouds)
        assertEquals(3, scenes[1].rain)
        assertEquals(RAIN, scenes[1].top)
    }
    @Test fun windDirections() {
        assertEquals(37.0, apparentWind(20,17,0.0), 0.001)
        assertEquals(3.0, apparentWind(20,17,180.0), 0.001)
        assertEquals(hypot(20.0,17.0), apparentWind(20,17,90.0), 0.001)
        assertEquals(0.0, apparentWind(20,20,180.0), 0.001)
        assertEquals(10.0, apparentWind(20,30,180.0), 0.001)
        assertEquals(20.0, apparentWind(20,0,90.0), 0.001)
    }
    @Test fun lightEffortAndSpeedChangeColdAdvice() {
        assertEquals("Frais à froid", advice(h).comfort)
        assertEquals("Froid", advice(h, Ride(effort = Effort.LOW)).comfort)
        assertEquals("Froid", advice(h, Ride(30)).comfort)
        assertEquals("Très froid", advice(h.copy(temp = 0.0)).comfort)
        assertTrue(THERMAL in advice(h).wear)
        assertFalse(THERMAL in advice(h.copy(feels = 8.0)).wear)
    }
    @Test fun precipitationOverridesWind() {
        assertTrue(SHELL in advice(h).wear)
        assertTrue(RAIN in advice(h.copy(risk=30)).pack)
        assertFalse(RAIN in advice(h.copy(risk=59)).wear)
        assertTrue(RAIN in advice(h.copy(risk=60)).wear)
        assertTrue(RAIN in advice(h.copy(mm=0.2)).wear)
        assertTrue(RAIN in advice(h.copy(wetNow=true)).wear)
        assertTrue(advice(h.copy(code=95)).reason.contains("Orage"))
        assertTrue(advice(h.copy(gust=45)).reason.contains("Rafales"))
    }
    @Test fun heatAndHumidity() {
        assertEquals("Chaud et humide",advice(h.copy(temp=29.0)).comfort)
        assertEquals("Chaud",advice(h.copy(temp=29.0,humidity=30)).comfort)
        assertTrue(MITTS in advice(h.copy(temp=21.0)).optional)
        assertTrue(SHORTS in advice(h.copy(temp=17.0),Ride(effort=Effort.HIGH)).wear)
        assertTrue(LEG in advice(h.copy(temp=17.0)).wear)
    }
    @Test fun incompleteWeather() {
        assertNull(recommend(h.copy(temp=null),Ride()))
        assertTrue(advice(h.copy(wind=null)).air.contains("indisponible"))
        assertTrue(advice(h.copy(risk=null)).reason.contains("inconnu"))
    }
    @Test fun intervalEndingNextHour() {
        val forecast = parseForecast(data().toString(),t+1200)
        assertEquals(24,forecast.hours.size)
        val first = forecast.hours.first()
        assertEquals(20,first.risk)
        assertEquals(0.0,first.mm)
        assertEquals(18,first.gust)
        assertEquals(90,forecast.hours[1].risk)
        assertNull(forecast.hours[2].risk)
        assertNull(forecast.hours[2].mm)
        assertEquals(1.0,parseForecast(data().toString(), t+3600).hours.first().temp)
    }
    @Test fun onlyFreshCurrent() {
        val data = data().put("current",JSONObject().put("time",t).put("temperature_2m",15.5).put("precipitation",0.1))
        val current = parseForecast(data.toString(), t+60).hours.first()
        assertEquals(15.5, current.temp)
        assertTrue(current.wetNow)
        assertEquals(0.0,parseForecast(data.toString(),t+1900).hours.first().temp)
    }
    @Test fun clocksChange() {
        val zone = ZoneId.of("Europe/Paris")
        assertEquals("01:00", time(t,zone))
        assertEquals("03:00", time(t+3600,zone))
        val autumn = Instant.parse("2026-10-25T00:00:00Z").epochSecond
        val hours = parseForecast(data(autumn).toString(), autumn).hours
        assertEquals("02:00",time(hours[0].time,zone))
        assertEquals("02:00",time(hours[1].time,zone))
        assertNotEquals(time(hours[0].time,zone,"HH:mm XXX"),time(hours[1].time,zone,"HH:mm XXX"))
    }
    @Test fun expiredMissingOrMalformed() {
        assertTrue(runCatching { parseForecast(data().toString(),t+30*3600) }.isFailure)
        assertTrue(runCatching { parseForecast("{}",t) }.isFailure)
        assertTrue(runCatching { parseForecast("not JSON",t) }.isFailure)
    }
    private fun manifest(host: String) = """{"host":"$host","radar":{
        "past":[{"time":$t,"path":"/v2/radar/$t"},{"time":${t-600},"path":"/v2/radar/${t-600}"},
                {"time":${t+600},"path":"/v2/radar/x"},{"time":$t,"path":"/v2/radar/$t"}],
        "nowcast":[{"time":$t,"path":"/v2/radar/forecast"}]}}"""
    @Test fun onlyUniqueObservedFrames() {
        val frames = observations(manifest("https://tilecache.rainviewer.com"),t)
        assertEquals(listOf(t-600,t),frames.map { it.time })
        assertTrue(frames.last().tiles.endsWith("/512/{z}/{x}/{y}/2/1_1.png"))
    }
    @Test fun untrustedAndExpiredRadar() {
        assertTrue(runCatching { observations(manifest("https://example.com"),t) }.isFailure)
        assertTrue(runCatching { observations(manifest("https://tilecache.rainviewer.com"),t+15000) }.isFailure)
    }
}
