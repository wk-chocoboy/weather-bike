package fr.bikeweather

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WeekTest : ResourceFixture() {
    private val zone = ZoneId.of("Europe/Paris")
    private val today = LocalDate.of(2026, 3, 29)
    private fun series(first: LocalDate): JSONObject {
        val start = first.atStartOfDay(zone).toEpochSecond()
        return JSONObject().put("time", JSONArray((0..6).map { start + it * 86400 }))
            .put("temperature_2m_min", JSONArray("[-3.4,0]"))
            .put("temperature_2m_max", JSONArray("[9.8,0]"))
            .put("weather_code", JSONArray("[61,3]"))
            .put("wind_speed_10m_max", JSONArray("[17.6,-1]"))
            .put("wind_gusts_10m_max", JSONArray("[28.1]"))
            .put("precipitation_probability_max", JSONArray("[80,null,0,120]"))
            .put("precipitation_sum", JSONArray("[2.3,null,0,-1]"))
    }

    @Test fun dailyValuesDoNotShiftOrReplaceUnknownWithZero() {
        val days = parseDays(series(today), zone, today)
        assertEquals(Day(today, 61, -3, 10, 80, 2.3, 18, 28), days[0])
        assertEquals(Day(today.plusDays(1), 3, 0, 0, null, null, null, null), days[1])
        assertEquals(0, days[2].risk)
        assertEquals(0.0, days[2].mm)
        assertNull(days[3].risk)
        assertNull(days[3].mm)
    }

    @Test fun sevenLocalDatesAcrossBothClockChanges() {
        for (start in listOf(today, LocalDate.of(2026, 10, 25))) {
            assertEquals((0L..6L).map { start.plusDays(it) }, parseDays(series(start), zone, start).map { it.date })
        }
    }

    @Test fun yesterdayIsRemovedAfterMidnightAndDuplicatesAreIgnored() {
        val data = series(today)
        val times = data.getJSONArray("time")
        times.put(times.getLong(2)).put(JSONObject.NULL)
        val days = parseDays(data, zone, today.plusDays(1))
        assertEquals(6, days.size)
        assertEquals(0, days.first().low)
        assertEquals(today.plusDays(6), days.last().date)
    }

    @Test fun olderCacheStillGives24Departures() {
        val start = today.atStartOfDay(zone).toEpochSecond()
        val data = JSONObject().put("timezone", zone.id).put("hourly", JSONObject()
            .put("time", JSONArray((0..25).map { start + it * 3600 }))
            .put("temperature_2m", JSONArray((0..25).toList())))
        val old = parseForecast(data.toString(), start)
        val current = parseForecast(data.put("daily", series(today)).toString(), start)
        assertTrue(old.days.isEmpty())
        assertEquals(24, current.hours.size)
        assertEquals(old.hours, current.hours)
        assertEquals(7, current.days.size)
    }
}
