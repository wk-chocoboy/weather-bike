package fr.bikeweather

import org.junit.Assert.*
import org.junit.Test

class ApiUsageTest : ResourceFixture() {
    private val a = Place("A",48.9,2.1)
    private val b = Place("B",48.8,2.2)
    private val path = CycleRoute(15000.0,listOf(a,b))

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
}
