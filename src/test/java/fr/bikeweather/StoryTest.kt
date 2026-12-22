package fr.bikeweather

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class StoryTest : ResourceFixture() {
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

    @Test fun todayHasOneForecastThroughoutTheMovie() {
        val story = h.todayStory(advice, zone, start, start - 60, false)
        assertFalse(story.trip)
        assertTrue(story.distance.isEmpty())
        assertEquals(1, story.frames.size)
        assertEquals("23:30", story.frames.single().localTime)
        assertTrue(story.departure.contains("21/12/2026 · 23:30"))
        assertEquals(h.scene(advice.wear), story.frames.single().scene)
        assertFalse(story.toString().contains("privé"))
        for (i in 0..360) assertEquals(0, story.stageAt(i * 1_000_000L / 30))
    }

    @Test fun currentDepartureAndOutfitUseLocalData() {
        val now = start + 360
        val wear = listOf(Gear.BASE, Gear.RAIN, Gear.PANTS, Gear.RAIN_GLOVES)
        val story = h.todayStory(advice.copy(wear = wear), zone, start - 1800, now, true)
        assertEquals("23:36", story.frames.single().localTime)
        assertEquals(wear.drop(1), story.gear)
        assertTrue(story.stamp.contains("anciennes"))
        assertEquals("Imperméable · Pantalon long", story.outfit)
    }

    @Test fun threeMessagesKeepTheSameStopsAndWeather() {
        val trip = plan.story(zone,start,start,5500.0)
        assertTrue(trip.trip)
        assertEquals(listOf("Je pars rouler !", "Qui vient avec moi ?", "Ma tenue du jour"),
            StoryMessage.entries.map { it.title })
        for (message in StoryMessage.entries) {
            val video = trip.copy(message = message)
            assertEquals(trip.frames,video.frames)
            assertEquals(listOf(0,0,1,1,2,2),listOf(0L,3999999L,4000000L,7999999L,8000000L,12000000L).map(video::stageAt))
        }
    }

    @Test fun todayMissingWeatherDoesNotImplyZero() {
        val story = h.copy(risk=null, wind=null).todayStory(advice,zone,0,start,false)
        assertEquals("Pluie — · Vent —",story.frames.single().weather)
        assertEquals("Actualisation inconnue",story.stamp)
    }

    @Test fun cacheOnlyReusesTheSameAvailableExport() {
        val story = plan.story(zone,start,start)
        val cache = StoryVideoCache()
        val file = java.io.File.createTempFile("story-test", ".mp4")
        try {
            file.writeText("test")
            cache.store(story, file)
            assertEquals(file, cache.find(story.copy()))
            assertNull(cache.find(story.copy(message = StoryMessage.KIT)))
            assertNull(cache.find(story.copy(avatar = Avatar(frame = 3))))
            assertNull(cache.find(story.copy(departure = "09:00")))
            assertNull(cache.find(story.copy(stamp = "anciennes")))
            cache.clear()
            assertNull(cache.find(story))
            cache.store(story, file)
            file.delete()
            assertNull(cache.find(story))
        } finally { file.delete() }
    }

    @Test fun riderAndPreviewClocks() {
        assertEquals(.55f, Pedaling.phase(1_000_000L), .00001f)
        assertEquals(.6f, Pedaling.phase(12_000_000L), .00001f)
        assertEquals(0f, Pedaling.phase(20_000_000L), .00001f)
        for (hz in listOf(60, 90, 120)) {
            val ticks = (0 until hz).map { previewTick(it * 1000L / hz, true) }
            assertEquals(24, ticks.distinct().size)
        }
        assertEquals(25L, previewTick(1000L, false))
    }
}
