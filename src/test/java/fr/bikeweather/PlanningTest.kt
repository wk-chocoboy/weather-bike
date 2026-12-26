package fr.bikeweather

import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test

class PlanningTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val now = Instant.parse("2026-12-26T17:21:00Z").epochSecond
    private val origin = Place("Paris",48.86,2.35)
    private val destination = Place("Louvre",48.86,2.34)

    @Test fun sevenLocalDatesAcrossYearEnd() {
        val times = tripTimes(now,zone)
        assertEquals(6+6*24,times.size)
        assertEquals(Instant.parse("2026-12-26T17:00:00Z").epochSecond,times.first())
        assertEquals(Instant.parse("2027-01-01T22:00:00Z").epochSecond,times.last())
    }

    @Test fun clockChangesDoNotCreateMissingOrDuplicateInstants() {
        val spring = tripTimes(Instant.parse("2026-03-28T23:00:00Z").epochSecond,zone)
        val autumn = tripTimes(Instant.parse("2026-10-24T22:00:00Z").epochSecond,zone)
        assertEquals(167,spring.size)
        assertEquals(169,autumn.size)
        assertEquals(autumn.size,autumn.distinct().size)
        assertEquals(3,Instant.ofEpochSecond(spring[2]).atZone(zone).hour)
        assertEquals(2,Instant.ofEpochSecond(autumn[3]).atZone(zone).hour)
    }

    @Test fun newTripKeepsTimeAndRestoresLocationWithoutCalculating() {
        val m = TripModel(CoroutineScope(Dispatchers.Unconfined))
        val selected = tripTimes(now,zone).last()
        m.begin(origin,selected)
        m.choose(false,destination)
        assertEquals(destination,m.to)
        assertEquals(selected,m.departure)
        assertTrue(m.pending.isEmpty() && m.error.isEmpty())
        m.swap()
        assertEquals(destination,m.from)
        m.page = TripPage.WEATHER
        m.begin(origin,selected)
        assertEquals(TripPage.EDIT,m.page)
        assertNull(m.to)
        assertNull(m.route)
        assertEquals(origin,m.from)
        assertEquals(selected,m.departure)
    }

    @Test fun routeForecastIncludesFinalDayAndReturn() {
        val route = CycleRoute(12000.0,listOf(origin,destination))
        val count = routeWeatherUrl(route).substringAfter("forecast_hours=").substringBefore('&').toInt()
        assertTrue(count >= 169 + 2 + 1)
        assertTrue(routeAirUrl(route).contains("forecast_hours=96&"))
    }
}
