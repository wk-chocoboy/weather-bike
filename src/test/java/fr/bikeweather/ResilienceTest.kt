package fr.bikeweather

import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ResilienceTest : ResourceFixture() {
    @Test fun automaticLocationDoesNotRenewWithWeather() {
        val values = mapOf("name" to "My location", "time" to 22000L, "locatedAt" to 1000L)
        assertFalse(expiredLocation(values, 22599))
        assertTrue(expiredLocation(values, 22600))
        assertTrue(expiredLocation(values, 999))
        assertTrue(expiredLocation(values - "locatedAt", 43600))
        assertFalse(expiredLocation(mapOf("name" to "Bezons"), 43600))
    }

    @Test fun purgePreservesRecentSharesAndOtherCacheFiles() {
        val dir = Files.createTempDirectory("bw-private").toFile()
        try {
            val clock = System.currentTimeMillis()
            fun old(name: String) = dir.resolve(name).apply {
                parentFile?.mkdirs()
                writeText("test")
                check(setLastModified(clock - 86_401_000))
            }
            val expired = listOf(old("story/BW_1.mp4"), old("story-camera/photo_1.jpg"), old("BW_1.png"))
            val recent = old("story/BW_2.mp4").apply { check(setLastModified(clock - 60000)) }
            val unrelated = old("other.png")
            purgeStoryFiles(dir, clock)
            assertTrue(expired.none { it.exists() })
            assertTrue(recent.exists() && unrelated.exists())
        } finally { dir.deleteRecursively() }
    }

    @Test fun limitCountsBytesWithAndWithoutAdvertisedLength() {
        assertEquals("é", "é".toResponseBody().boundedText(2))
        assertThrows(IOException::class.java) { "é".toResponseBody().boundedText(1) }
        val unknown = object : ResponseBody() {
            private val bytes = Buffer().writeUtf8("12345")
            override fun contentType(): MediaType? = null
            override fun contentLength() = -1L
            override fun source() = bytes
        }
        assertThrows(IOException::class.java) { unknown.boundedText(4) }
    }

    @Test fun cancellationReachesTransportWhileWaitingForHeaders() = runBlocking {
        val waiting = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor {
            waiting.complete(Unit)
            release.await(5, TimeUnit.SECONDS)
            throw IOException("offline")
        }.build()
        try {
            val call = client.newCall(Request.Builder().url("https://example.invalid/").build())
            val task = launch { call.readJson(256) }
            withTimeout(3000) { waiting.await(); task.cancelAndJoin() }
            assertTrue(call.isCanceled())
        } finally {
            release.countDown()
            client.dispatcher.executorService.shutdown()
        }
    }

    @Test fun replacementAndForgetDiscardOldRouteAndCache() = runBlocking {
        val origin = Place("A", 48.0, 2.0)
        val first = Place("B", 48.1, 2.1)
        val next = Place("C", 48.2, 2.2)
        val pending = CompletableDeferred<CycleRoute>()
        var calls = 0
        var clock = 100000L
        val model = TripModel(this, { clock }, { a, b ->
            calls++
            if (b == first) pending.await() else CycleRoute(3000.0, listOf(a,b))
        }, { emptyList() }, { emptyList() }, Dispatchers.Unconfined)
        model.begin(origin)
        model.choose(false, first)
        model.calculate()
        yield()
        model.choose(false, next)
        model.calculate()
        pending.complete(CycleRoute(1200.0, listOf(origin, first)))
        yield()
        assertEquals(next, model.route?.line?.last())
        model.calculate()
        yield()
        assertEquals(2, calls)
        clock += 1800
        model.calculate()
        yield()
        assertEquals(3, calls)
        model.forget()
        assertNull(model.route)
        assertNull(model.from)
        assertNull(model.to)
        model.begin(origin)
        model.choose(false, next)
        model.calculate()
        yield()
        assertEquals(4, calls)
    }

    @Test fun localDayRetainsBothRepeatedHoursAndSkipsMissingHour() {
        val paris = ZoneId.of("Europe/Paris")
        for ((date, size) in listOf("2026-03-29" to 23, "2026-10-25" to 25)) {
            val start = LocalDate.parse(date).atStartOfDay(paris).toEpochSecond()
            val hours = (-1..26).map { Hour(start + it * 3600L, 15.0, null, null, 10, 0, 20, 0, 0.0, 0) }
            val result = hours.onLocalDay(start + 5400, paris)
            assertEquals(size, result.size)
            assertEquals(start, result.first().time)
            assertEquals(start + (size - 1) * 3600, result.last().time)
        }
    }
}
