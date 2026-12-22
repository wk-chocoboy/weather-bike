package fr.bikeweather

import fr.bikeweather.Gear.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class RideSceneTest : ResourceFixture() {
    private val hour = Hour(0, 21.0, null, null, 8, null, 12, 90, 0.0, 0)

    @Test fun packedRaincoatDoesNotChangeTheSkyOrClothes() {
        val advice = recommend(hour, Ride())!!
        assertTrue(RAIN in advice.pack)
        assertEquals(RideScene(LIGHT, SHORTS, 0, 0, 0), hour.scene(advice.wear))
        val wet = hour.copy(code = 82, mm = 5.0, gust = 49)
        assertEquals(RideScene(RAIN, SHORTS, 2, 3, 4), wet.scene(recommend(wet, Ride())!!.wear))
    }

    @Test fun combinedLayersAndWeather() {
        val worn = listOf(LIGHT, ARM, SHORTS, LEG)
        assertEquals(RideScene(ARM, LEG, 1, 0, 2), hour.copy(clouds = 57, wind = 15).scene(worn))
        assertEquals(RAIN_PANTS, hour.scene(worn + RAIN_PANTS).bottom)
        assertEquals(0, hour.copy(code = 73, mm = 5.0).scene(worn).rain)
        assertEquals(1, hour.copy(wetNow = true).scene(worn).rain)
        assertEquals(2, hour.copy(mm = 1.0).scene(worn).rain)
        assertEquals(5, hour.copy(daylight = false).scene(worn).sky)
    }

    @Test fun assembledLayersHaveUniqueIdsAndBothLegs() {
        val tops = listOf(LIGHT, LONG, WINTER, SHELL, RAIN, ARM)
        val bottoms = listOf(PANTS, SHORTS, LEG, TIGHTS, RAIN_PANTS)
        for (wind in 0..2) for (i in 0..8) {
            val scene = RideScene(tops[i%6], bottoms[i%5], wind, maxOf(0,i-5), if (i<6) i else 4)
            val doc = JSONObject(scene.json { File("src/main/assets/ride/$it.json").readText() })
            val layers = doc.getJSONArray("layers")
            val parts = (0 until layers.length()).map { layers.getJSONObject(it) }
            assertEquals(parts.size, parts.map { it.getInt("ind") }.distinct().size)
            assertEquals(2, parts.count { it.getString("nm").startsWith("Jambe") })
            assertTrue(parts.all { it.getInt("ty")==4 && it.getInt("op")==60 })
        }
    }
}
