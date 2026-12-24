package fr.bikeweather

import org.junit.Assert.*
import org.junit.Test

class CounterTest : ResourceFixture() {
    private val a = Place("A",48.9,2.1)
    private val b = Place("B",48.8,2.2)
    private val path = CycleRoute(15000.0,listOf(a,b))

    @Test fun hourlyGustRemainsAndCurrentDuplicateIsGone() {
        val url = forecastUrl(a)
        assertFalse(url.substringAfter("current=").substringBefore('&').contains("wind_gusts_10m"))
        assertTrue(url.substringAfter("hourly=").substringBefore('&').contains("wind_gusts_10m"))
        assertEquals(ApiCall.FORECAST to 27,weatherCost(url))
        assertEquals(ApiCall.AIR to 11,weatherCost(airUrl(a)))
        assertEquals(ApiCall.CITY to 10,weatherCost("https://geocoding-api.open-meteo.com/v1/search?name=A"))
    }

    @Test fun groupRequestsCountAllThreeLocations() {
        assertEquals(ApiCall.TRIP_FORECAST to 33,weatherCost(routeWeatherUrl(path)))
        assertEquals(ApiCall.TRIP_AIR to 30,weatherCost(routeAirUrl(path)))
    }

    @Test fun summaryShowsEstimatedUnitsInFrench() {
        val text = labelText(R.string.api_totals,3.8,1,1,0,0,0,0,0,12)
        assertTrue(text.contains("3,8"))
        assertTrue(text.contains("12"))
    }
}
