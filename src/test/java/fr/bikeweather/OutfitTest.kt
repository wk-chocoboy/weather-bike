package fr.bikeweather

import fr.bikeweather.Gear.*
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneOffset

class OutfitTest : ResourceFixture() {
    private val start = Hour(0, 8.0, 4.25, 80, 17, 120, 27, 10, 0.0, 0)
    private fun outfit(h: Hour = start, ride: Ride = Ride()) = recommend(h, ride)!!

    @Test fun layersRemainUnderTheRainJacket() {
        val dry = outfit()
        assertTrue(dry.wear.containsAll(listOf(THERMAL, LONG, SHELL, PANTS, WARM_GLOVES, SOCKS, EARS)))
        val wet = outfit(start.copy(wetNow = true))
        assertTrue(wet.wear.containsAll(listOf(THERMAL, LONG, RAIN, RAIN_GLOVES, SHOES)))
        assertFalse(SHELL in wet.wear)
        val frosty = outfit(start.copy(temp = 3.0))
        assertTrue(frosty.wear.containsAll(listOf(WINTER, TIGHTS, CAP, NECK, SOCKS)))
    }

    @Test fun sensitivityEffortAndDuration() {
        val cool = start.copy(feels = 8.0)
        assertTrue(SHOES in outfit(cool).optional)
        assertTrue(SHOES in outfit(cool, Ride(minutes = 60)).wear)
        val sensitive = outfit(cool, Ride(sensitivity = Sensitivity.COLD))
        assertTrue(sensitive.wear.containsAll(listOf(SHOES, NECK, WARM_GLOVES)))
        assertFalse(SHOES in outfit(cool, Ride(sensitivity = Sensitivity.WARM)).optional)
        val hard = outfit(ride = Ride(effort = Effort.HIGH))
        assertTrue(SHELL in hard.pack)
        assertFalse(SHELL in hard.wear)
        assertTrue(WARM_GLOVES in hard.wear)
        assertTrue(THERMAL in outfit(cool, Ride(effort = Effort.LOW)).wear)
    }

    @Test fun windDoesNotReplaceBaseAndCloselySpacedThresholds() {
        val mild = start.copy(temp = 13.0, feels = 12.0, wind = 24)
        assertTrue(LONG in outfit(mild).wear)
        assertFalse(SHELL in outfit(mild).pack)
        val windy = outfit(mild.copy(wind = 25))
        assertTrue(LONG in windy.wear && SHELL in windy.pack)
        assertTrue(SHELL in outfit(mild.copy(temp = 12.99)).wear)
        val warmer = mild.copy(temp = 16.0)
        assertTrue(outfit(warmer).wear.containsAll(listOf(LIGHT, SHORTS, ARM, LEG)))
        assertTrue(LEG in outfit(warmer, Ride(effort = Effort.HIGH)).optional)
        assertTrue(PANTS in outfit(warmer, Ride(effort = Effort.LOW)).wear)
    }

    @Test fun warmShowersVsRainAtDeparture() {
        val warm = start.copy(temp = 22.0, feels = 22.0, risk = 60)
        assertTrue(RAIN in outfit(warm).pack)
        assertTrue(LIGHT in outfit(warm).wear)
        assertTrue(RAIN in outfit(warm.copy(temp = 15.99)).wear)
        assertTrue(RAIN in outfit(warm.copy(temp = 16.0)).pack)
        assertTrue(RAIN in outfit(warm.copy(code = 61)).wear)
        assertTrue(RAIN in outfit(warm.copy(mm = 0.2)).wear)
        assertFalse(RAIN in outfit(warm.copy(risk = 29)).pack)
    }

    @Test fun changingWeatherOverlapsOnlyTheSelectedTrip() {
        val mild = start.copy(temp = 20.0, feels = 19.0)
        val storm = start.copy(time = 3600, code = 95, gust = 55)
        val f = Forecast(ZoneOffset.UTC, listOf(mild, storm, start.copy(time = 7200)))
        val endsExactly = f.outfit(mild, Ride(minutes = 30), 1800)!!
        assertFalse(RAIN in endsExactly.pack)
        assertFalse(endsExactly.reason.contains("Orage"))
        val spans = f.outfit(mild, Ride(minutes = 30), 1801)!!
        assertTrue(spans.pack.containsAll(listOf(RAIN, SHOES, LEG, ARM, EARS, SOCKS)))
        assertTrue(spans.reason.contains("Orage") && spans.reason.contains("55 km/h"))
        assertTrue(RAIN in f.outfit(storm, Ride(), 10)!!.wear)
        assertTrue(f.outfit(f.hours.last(), Ride(minutes = 90), 0)!!.reason.contains("partielles"))
    }

    @Test fun shellForColdDepartureAndRainProtectionForLater() {
        val next = start.copy(time = 3600, risk = 85)
        val f = Forecast(ZoneOffset.UTC, listOf(start, next))
        val now = f.outfit(start, Ride(minutes = 90), 0)!!
        assertTrue(SHELL in now.wear && RAIN in now.pack)
        assertTrue(now.reason.contains("plus tard"))
        val later = f.outfit(next, Ride(), 0)!!
        assertTrue(RAIN in later.wear && SHELL !in later.wear && SHELL !in later.pack)
    }

    @Test fun noDuplicateGearOrCompetingShellsAcrossProfiles() {
        for (temp in listOf(-2, 5, 6, 8, 10, 13, 15, 16, 19, 22, 28)) {
            for (s in Sensitivity.entries) for (e in Effort.entries) {
                for (prob in listOf(null, 10, 30, 60)) for (wet in listOf(true, false)) {
                    val h = start.copy(temp = temp.toDouble(), risk = prob, wetNow = wet)
                    val a = recommend(h, Ride(20, e, 90, s), listOf(start.copy(time = 3600, risk = prob)))!!
                    val all = a.wear + a.pack + a.optional
                    assertEquals(all.size, all.distinct().size)
                    // On peut porter le coupe-vent et réserver la veste de pluie pour une averse.
                    if (RAIN in all && SHELL in all) {
                        assertTrue(SHELL in a.wear && RAIN in a.pack)
                    }
                    assertEquals(1, a.wear.count { it in listOf(WINTER, LONG, LIGHT) })
                    assertEquals(1, a.wear.count { it in listOf(TIGHTS, PANTS, SHORTS) })
                }
            }
        }
    }
}
