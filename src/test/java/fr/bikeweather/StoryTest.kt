package fr.bikeweather

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class StoryTest {
    private val start = Instant.parse("2026-12-21T22:30:00Z").epochSecond
    private val zone = ZoneId.of("Europe/Paris")
    private val h = Hour(start,8.0,6.0,65,19,180,22,45,0.0,1)
    private val advice = Advice("", "", listOf(Gear.SHELL,Gear.TIGHTS), emptyList(), emptyList(), "privé")
    private val plan = TripPlan(Ride(), listOf(Passage(start,h),Passage(start+1800,null),
        Passage(start+3600,h.copy(temp=11.0,risk=null,wind=null))),advice)

    @Test fun timesAndClothingFollowPlan() {
        val story = plan.story(zone,start,start)
        assertEquals("Lundi 21 décembre",story.date)
        assertEquals("23:30",story.frames.first().localTime)
        assertEquals("",story.stamp)
        assertEquals("Arrivée · 22/12 00:30",story.frames.last().title)
        assertEquals(h.scene(advice.wear),story.frames.first().scene)
        assertTrue(story.outfit.contains(Gear.SHELL.label))
        assertFalse(story.toString().contains("privé"))
    }

    @Test fun missingAndOldValuesAreExplicit() {
        val story = plan.story(zone,start-1800,start)
        assertTrue(story.stamp.contains("anciennes"))
        assertNull(story.frames[1].scene)
        assertEquals("Pluie — · Vent —",story.frames.last().weather)
        assertTrue(plan.story(zone,0,start).stamp.contains("inconnue"))
    }

    @Test fun dayAndNightFollowEachStopEvenInRain() {
        val wet = h.copy(daylight=false, mm=2.0, code=63)
        val trip = plan.copy(stops=listOf(Passage(start,wet),
            Passage(start+1800,h.copy(daylight=true)), Passage(start+3600,h.copy(code=73))))
        val story = trip.story(zone,start,start,24000.0)
        assertTrue(story.frames.first().night)
        assertEquals(2,story.frames.first().scene?.rain)
        assertFalse(story.frames[1].night)
        assertTrue(story.frames.last().snow)
        assertEquals("00:30 +1j",story.frames.last().localTime)
        assertEquals("Sortie prévue · 24 km",story.headline)
        assertEquals("24 km",story.distance)
    }

    @Test fun fullHourAndShortDistanceUseLocalFormat() {
        val trip = plan.copy(stops=plan.stops.map { it.copy(instant=it.instant+1800) })
        val story = trip.story(zone,start,start,850.0)
        assertEquals("Mardi 22 décembre",story.date)
        assertEquals("850 m",story.distance)
        assertEquals("00:00",story.frames.first().localTime)
        assertNull(story.photo)
    }

    @Test fun compactStoryHeader() {
        val story = plan.story(zone,start,start,5500.0)
        assertEquals("Sortie prévue · 5,5 km",story.headline)
        assertEquals("Pluie 45 % · Vent 19 km/h",story.frames.first().weather)
        assertEquals("8 °C",story.frames.first().temperature)
    }
}
