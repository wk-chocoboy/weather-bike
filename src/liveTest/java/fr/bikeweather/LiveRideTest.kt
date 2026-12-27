package fr.bikeweather

import java.io.File
import org.json.JSONObject
import org.junit.Test

class LiveRideTest : ResourceFixture() {
    @Test fun departures() = kotlinx.coroutines.runBlocking<Unit> {
        val raw = fetch(forecastUrl(Place("Marseille", 43.2965, 5.3698)))
        val stamp = now()
        val forecast = parseForecast(raw, stamp)
        check(forecast.hours.size == 24)
        val scenes = forecast.hours.map { hour ->
            check(hour.clouds != null)
            val wear = checkNotNull(forecast.outfit(hour, Ride(), stamp)).wear
            hour.scene(wear)
        }
        for (scene in scenes.distinct()) {
            val doc = JSONObject(scene.json { File("src/main/assets/ride/$it.json").readText() })
            check(doc.getJSONArray("layers").length() >= 11)
        }
        println("24 départs, ${scenes.distinct().size} scènes distinctes")
    }
}
