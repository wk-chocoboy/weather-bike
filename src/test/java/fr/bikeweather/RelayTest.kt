package fr.bikeweather

import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RelayTest : ResourceFixture() {
    private val stage = if (BuildConfig.BUILD_TYPE == "debug") "dev" else "prod"
    private val base = "https://bike-weather-api-$stage.walid-kebbati.workers.dev/v1"

    @Test fun serviceUnavailableIsRecoverable() {
        assertEquals(labelText(R.string.error_route_service), routingError(Unavailable(503)))
    }

    private val token = "x".repeat(32)
    private fun body(request: okhttp3.Request): JSONObject {
        val buffer = Buffer()
        request.body!!.writeTo(buffer)
        val raw = buffer.readUtf8()
        assertFalse(raw.contains(token))
        assertEquals("POST", request.method)
        assertNull(request.header("Authorization"))
        assertEquals(token, request.header("X-Firebase-AppCheck"))
        assertNull(request.url.query)
        return JSONObject(raw)
    }

    @Test fun searchKeepsAddressOutOfUrl() {
        val request = TripRelay.addressRequest(token, "  République, Paris ")
        assertEquals("$base/search", request.url.toString())
        assertEquals("République, Paris", body(request).getString("text"))
    }

    @Test fun routeSendsOnlyTwoLongitudeLatitudePairs() {
        val request = TripRelay.routeRequest(token, Place("A",48.9,2.1), Place("B",48.8,2.2))
        assertEquals("$base/route", request.url.toString())
        val data = body(request)
        assertEquals(1, data.length())
        assertEquals("[[2.1,48.9],[2.2,48.8]]", data.getJSONArray("coordinates").toString())
    }

    @Test fun invalidInputRejectedLocally() {
        assertFalse(TripRelay.valid("x".repeat(31)))
        assertFalse(TripRelay.valid(token + "\n"))
        assertTrue(TripRelay.valid(token.repeat(30)))
        for (text in listOf(" a ", "ab", "a".repeat(161)))
            assertTrue(runCatching { TripRelay.addressRequest(token, text) }.isFailure)
    }
}
