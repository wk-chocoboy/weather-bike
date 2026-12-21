package fr.bikeweather

import okhttp3.Request
import org.json.JSONObject
import org.junit.Test
import java.time.Instant
import java.nio.ByteBuffer
import java.io.File
import kotlin.math.*

class LiveApiTest {
    @Test fun bezons() = weather("Bezons", "Europe/Paris")
    @Test fun marseille() = weather("Marseille", "Europe/Paris")
    @Test fun montreal() = weather("Montréal", "America/Toronto")

    @Test fun airBezons() {
        val place = Place("Bezons", 48.92426, 2.2128)
        val f = parseForecast(fetch(forecastUrl(place)), now())
        val raw = fetch(airUrl(place))
        val air = parseAir(raw)
        val data = JSONObject(raw).getJSONObject("hourly")
        val stamps = data.getJSONArray("time")
        for (h in f.hours) {
            val i = (0 until stamps.length()).first { stamps.getLong(it) == h.time }
            val a = air.hours.getValue(h.time)
            check(a.index == data.getJSONArray("european_aqi").getDouble(i).roundToInt())
            check(a.readings.values.all { it.concentration != null && it.index != null })
            check(a.dominant.isNotEmpty())
        }
        val peaks = f.days.map { air.peak(it.date, f.zone)?.hour?.index }
        println("AQI au départ · ${air.hours[f.hours.first().time]} · pics $peaks")
        check(peaks.take(4).all { it != null } && peaks.drop(4).all { it == null })
    }

    private fun weather(city: String, zone: String) {
        val place = cities(city).first { it.name.substringBefore(',') == city }
        val raw = fetch(forecastUrl(place))
        val json = JSONObject(raw)
        val stamp = now()
        val f = parseForecast(raw, stamp)
        val units = json.getJSONObject("hourly_units")
        println("${place.name} · ${f.zone} · $units")
        check(f.zone.id == zone && f.hours.size == 24)
        check(units.getString("temperature_2m") == "°C" && units.getString("wind_speed_10m") == "km/h")
        check(units.getString("precipitation") == "mm" && units.getString("precipitation_probability") == "%")
        val today = Instant.ofEpochSecond(stamp).atZone(f.zone).toLocalDate()
        check(f.days.map { it.date } == (0L..6).map { today.plusDays(it) })
        check(f.days.all { (it.low ?: Int.MAX_VALUE) <= (it.high ?: Int.MIN_VALUE) && it.wind != null })
        val current = json.getJSONObject("current")
        val h = f.hours.first()
        println("${Instant.ofEpochSecond(stamp)} · $current · $h · ${recommend(h, Ride())}")
        check(stamp - current.getLong("time") in 0..1800 && h.temp == current.getDouble("temperature_2m"))
        val hourly = json.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        f.hours.forEachIndexed { index, hour ->
            check(hour.time == h.time + 3600L * index && hour.wind != null && hour.feels != null)
            check(hour.humidity in 0..100 && hour.risk in 0..100 && hour.gust != null)
            val end = (0 until times.length()).first { times.getLong(it) == hour.time + 3600 }
            check(hour.risk == hourly.getJSONArray("precipitation_probability").getInt(end))
            check(hour.mm == hourly.getJSONArray("precipitation").getDouble(end))
            check(recommend(hour, Ride()) != null)
        }
    }

    private fun tile(template: String, zoom: Int, pixels: Int): Int {
        val n = 1 shl zoom
        val x = ((2.2128 + 180) * n / 360).toInt()
        val y = ((1 - asinh(tan(Math.toRadians(48.92426))) / PI) * n / 2).toInt()
        val url = template.replace("{z}", "$zoom").replace("{x}", "$x").replace("{y}", "$y")
        val request = Request.Builder().url(url).build()
        return tileClient.newCall(request).execute().use { response ->
            check(response.code == 200) { "$url · HTTP ${response.code}" }
            val bytes = response.body!!.bytes()
            val header = ByteBuffer.wrap(bytes)
            check(header.long == 0x89504e470d0a1a0aUL.toLong())
            check(header.getInt(16) == pixels && header.getInt(20) == pixels)
            println("$zoom/$x/$y · ${bytes.size} octets")
            File("build/tmp/liveTiles").apply { mkdirs() }
                .resolve("${bytes.contentHashCode()}.png").writeBytes(bytes)
            bytes.contentHashCode()
        }
    }

    @Test fun baseMap() {
        tile("https://tile.openstreetmap.org/{z}/{x}/{y}.png", 9, 256)
    }

    @Test fun precipitationMap() {
        val area = Area(Place("Bezons",48.92426,2.2128))
        val grid = parseGrid(fetch(area.url()),area,now())
        val quarters = grid.intervals(15)
        check(quarters.size == 96 && quarters.first().start <= now() && quarters.first().end > now())
        val hours = grid.intervals(60)
        check(hours.size == 24 && hours.last().end > now())
        hours.forEachIndexed { index, hour ->
            check(hour.amounts.size == SIDE*SIDE)
            val sum = quarters.subList(4*index,4*index+4).sumOf { it.localMm!! }
            check(abs(sum-hour.localMm!!) < 1e-6)
        }
        println("Début UTC ${Instant.ofEpochSecond(grid.first)}, cumuls horaires au centre : ${hours.map { it.localMm }}")
    }

    @Test fun aromeMap() {
        val place = Place("Bezons", 48.92426, 2.2128)
        val box = AromeBox.around(place)!!
        val forecast = box.parse(fetch(box.url()))
        val area = Area(place)
        val grid = parseGrid(fetch(area.url()), area, now())
        val frames = forecast.frames(grid.first, 15)
        check(frames.isNotEmpty() && frames.last().end >= grid.first + 86400)
        val images = grid.intervals(15, frames)
        check(images.all { it.hd != null && it.localMm != null && it.pixels(area).size == IMAGE_SIDE * IMAGE_SIDE })
        println("AROME HD · ${images.size} images, dont ${images.count { it.end - it.start == 900L }} au quart d'heure")
    }

    @Test fun rainHistory() {
        val raw = fetch("https://api.rainviewer.com/public/weather-maps.json")
        val stamp = now()
        val frames = observations(raw, stamp)
        println("${Instant.ofEpochSecond(stamp)} · ${frames.size} images · ${frames.map { Instant.ofEpochSecond(it.time) }}")
        check(frames.size >= 2 && stamp - frames.last().time in 0..1800)
        check(frames.zipWithNext().all { (a,b) -> a.time < b.time })
        val distinct = frames.map { tile(it.tiles, 7, 512) }.distinct().size
        // Une série entièrement sèche peut contenir des images identiques.
        println("$distinct images distinctes")
    }
}
