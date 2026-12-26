package fr.bikeweather

import org.junit.Assert.*
import org.junit.Test

class DepartureRulesTest {
    private val t = 1_800_000_000L
    private val clear = Hour(t,18.0,18.0,50,5,0,10,0,0.0,0,daylight=true)
    private fun series(vararg hours: Hour) = hours.mapIndexed { i,h -> h.copy(time=t+3600L*i) }
    private fun air(level: Int) = AirForecast((0..26).associate {
        val time = t+3600L*it
        time to AirHour(time,level,emptyMap())
    })
    private fun plan(vararg hours: Hour, minutes: Int = 30, offset: Long = 0, index: Int = 10) =
        DepartureRules.rank(series(*hours),t+offset,t+offset,Ride(minutes=minutes),air(index))

    @Test fun forecastReceivedBetweenMinuteTicks() {
        val received = t + 37
        fun at(clock: Long) = DepartureRules.rank(series(clear, clear), clock, received, Ride(), air(10))
        assertTrue(at(t).stale)
        assertFalse(at(received).stale)
        assertNotNull(at(received).ratings.first().score)
        assertFalse(at(received + 1799).stale)
        assertTrue(at(received + 1800).stale)
    }

    @Test fun halfOpenIntervalAndCompatibleStarts() {
        val storm = clear.copy(code=95)
        val short = plan(clear,clear,storm)
        assertEquals(0..1,short.compatible)
        assertEquals(t+7200,short.end)
        val long = plan(clear,clear,storm,minutes=120)
        assertEquals(0..0,long.compatible)
        assertEquals(Hazard.STORM,long.ratings[1].hazard)
        assertNull(plan(clear,storm,minutes=30,offset=2700).pick)
    }

    @Test fun durationWeightedThenWorst() {
        val breezy = clear.copy(wind=20,gust=30) // 89
        assertEquals(89.0,plan(breezy).ratings.first().score!!,.001)
        assertEquals(93.4,plan(clear,breezy,minutes=90).ratings.first().score!!,.001)
        assertEquals(92.3,plan(clear,breezy,offset=2700).ratings.first().score!!,.001)
    }

    @Test fun priorityHazardsEvenIfOtherDataMissing() {
        for (h in listOf(clear.copy(code=99),clear.copy(intervalCode=95),clear.copy(code=66),
            clear.copy(wind=35),clear.copy(gust=45),clear.copy(mm=5.0),clear.copy(temp=35.0),
            clear.copy(temp=-5.0),clear.copy(temp=1.0,mm=.1))) {
            val result = plan(clear,h.copy(risk=null),minutes=75)
            assertNull(result.pick)
            assertNotNull(result.ratings.first().hazard)
        }
        assertEquals(Hazard.AIR,plan(clear,index=81).ratings.first().hazard)
    }

    @Test fun capsAndRainBands() {
        for ((mm,expected) in listOf(.09 to 100,.1 to 94,.5 to 86,1.0 to 69,2.0 to 69)) {
            assertEquals(expected.toDouble(),plan(clear.copy(mm=mm)).ratings.first().score!!,.001)
        }
        for (result in listOf(plan(clear.copy(risk=71)),plan(clear.copy(gust=35)),plan(clear,index=61))) {
            assertNull(result.pick)
            assertEquals(69.0,result.ratings.first().score!!,.001)
        }
        val boundary = plan(clear.copy(wind=31,gust=34,mm=.1))
        assertEquals(70.0,boundary.ratings.first().score!!,.001)
        assertEquals(0,boundary.pick)
    }

    @Test fun weatherWindAndProfile() {
        val h = clear.copy(temp=8.0,feels=7.0)
        fun score(ride: Ride) = DepartureRules.rank(listOf(h),t,t,ride,air(0)).ratings.first().score!!
        assertTrue(score(Ride(speed=15)) > score(Ride(speed=30)))
        assertTrue(score(Ride(effort=Effort.HIGH)) > score(Ride(effort=Effort.LOW)))
        assertTrue(score(Ride()) > score(Ride(sensitivity=Sensitivity.COLD)))
        assertEquals(plan(h).ratings,plan(h.copy(direction=180)).ratings)
        assertEquals(95.0,plan(clear,clear.copy(daylight=false),minutes=90).ratings.first().score!!,.001)
    }

    @Test fun noGuessForStaleGapsOrMissingWeather() {
        val partial = DepartureRules.rank(listOf(clear),t,t,Ride(),null)
        assertTrue(partial.ratings.first().airMissing)
        assertEquals(100.0,partial.ratings.first().score!!,.001)
        assertTrue(DepartureRules.rank(listOf(clear),t,t-1800,Ride(),null).stale)
        for (h in listOf(clear.copy(wind=null),clear.copy(gust=null),clear.copy(temp=null),
            clear.copy(risk=null),clear.copy(mm=null),clear.copy(code=null))) {
            assertNull(plan(clear,h,minutes=75).pick)
        }
        assertNull(plan(clear,minutes=90).pick)
        assertNull(DepartureRules.rank(listOf(clear,clear.copy(time=t+7200)),t,t,Ride(minutes=180),null).pick)
    }

    @Test fun finalDepartureAndStableTieBreak() {
        val full = plan(*Array(26) { clear },minutes=180)
        assertEquals(24,full.ratings.size)
        assertEquals(100.0,full.ratings.last().score!!,.001)
        assertEquals(0,full.pick)
        val a = clear.copy(risk=10)
        assertEquals(1,plan(clear,a,a,minutes=120).pick)
        assertEquals(0,plan(a,clear).pick)
        assertEquals(1,plan(clear.copy(risk=25),clear).pick)
    }

    @Test fun weeklyWindowUsesLocalOffsetsAndChecksReturnAfterMidnight() {
        val hours = List(52) { clear.copy(time = t + it * 3600L, gust = if (it == 48) 60 else 10) }
        val day = DepartureRules.rank(hours,t,t,Ride(minutes=90),null,24,24)
        assertEquals(24,day.ratings.size)
        assertEquals(t+24*3600,day.start)
        assertEquals(Hazard.WIND,day.ratings.last().hazard)
        assertTrue(day.ratings.first().airMissing)
        assertTrue(DepartureRules.rank(hours,t,t-1800,Ride(),null,24,24).stale)
    }

    @Test fun localDayLengthFollowsClockChanges() {
        val zone = java.time.ZoneId.of("Europe/Paris")
        for ((date,count) in listOf("2026-03-29" to 23,"2026-10-25" to 25)) {
            val day = java.time.LocalDate.parse(date)
            val first = day.atStartOfDay(zone).toEpochSecond()
            val f = Forecast(zone,List(30) { clear.copy(time=first+(it-1)*3600L) })
            assertEquals(1..count,f.daySlots(day.toEpochDay()))
            assertNull(f.daySlots(day.plusDays(2).toEpochDay()))
        }
    }
}
