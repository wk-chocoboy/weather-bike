package fr.bikeweather

import org.junit.Assert.*
import org.junit.Test

class ApiUsageTest : ResourceFixture() {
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

    @Test fun refreshBoundaries() {
        assertFalse(needsWeather(119,true))
        assertTrue(needsWeather(120,true))
        assertFalse(needsWeather(1799,false))
        assertTrue(needsWeather(1800,false))
        assertTrue(needsWeather(-1,false))
    }

    @Test fun expiredOrPartialHoursAreNotReused() {
        assertTrue(recentTripWeather(3599,3500,0))
        assertFalse(recentTripWeather(3600,3500,0))
        assertFalse(recentTripWeather(3500,1700,0))
        assertFalse(recentTripWeather(3500,3400,null))
    }

    @Test fun cachePreservesDirectionAndExpires() {
        val cache = RecentTrips()
        val entry = cache.remember(a,b,100,path)
        assertSame(entry,cache.find(a,b,1899))
        assertNull(cache.find(b,a,1899))
        assertNull(cache.find(a,b,1900))
    }

    @Test fun clearAndEvictTrips() {
        val cache = RecentTrips()
        val c = Place("C",48.7,2.3)
        cache.remember(a,b,1,path)
        cache.remember(b,a,2,CycleRoute(15000.0,listOf(b,a)))
        cache.remember(a,c,3,CycleRoute(30000.0,listOf(a,c)))
        assertNull(cache.find(a,b,4))
        assertNotNull(cache.find(b,a,4))
        cache.clear()
        assertNull(cache.find(a,c,4))
    }

    @Test fun summaryShowsEstimatedUnitsInFrench() {
        val text = labelText(R.string.api_totals,3.8,1,1,0,0,0,0,0,12)
        assertTrue(text.contains("3,8"))
        assertTrue(text.contains("12"))
    }
}
