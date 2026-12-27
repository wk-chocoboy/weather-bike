package fr.bikeweather

import androidx.lifecycle.Lifecycle.Event.*
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class AuditRegressionTest {
    @Test fun invalidSettingsFallBackIndependently() {
        val values = mapOf("speed" to 23, "minutes" to 90, "sensitivity" to "COLD")
        for (invalid in listOf(-1, Int.MAX_VALUE, "2")) {
            assertEquals(Ride(23, Effort.NORMAL, 90, Sensitivity.COLD), restoredRide(values + ("effort" to invalid)))
        }
        assertEquals(Ride(effort = Effort.HIGH), restoredRide(mapOf("speed" to 0, "minutes" to 16,
            "effort" to 2, "sensitivity" to "old")))
        assertEquals(Ride(), restoredRide(emptyMap<String, Any>()))
    }

    @Test fun invalidCoordinatesCannotRestoreAPartialLocation() {
        val valid = mapOf("name" to "Bezons", "lat" to "48.93", "lon" to "2.21")
        assertEquals(Place("Bezons", 48.93, 2.21), restoredPlace(valid))
        valid.keys.forEach { assertNull(restoredPlace(valid - it)) }
        for (bad in listOf("name" to " ", "lat" to "NaN", "lat" to "-91", "lon" to "Infinity",
            "lon" to "181", "lat" to 0, "lon" to "abc")) assertNull(restoredPlace(valid + bad))
    }

    private val t = Instant.parse("2026-10-25T00:00:00Z").epochSecond
    private val hours = List(52) { Hour(t + 3600L * it, 18.0, 18.0, 50, 5, 0, 10, 0, 0.0, 0, daylight = true) }

    @Test fun planningChecksTheEntireRideAndTheAgeOfTheForecast() {
        val windy = hours.toMutableList().apply { set(1, hours[1].copy(gust = 55)) }
        fun check(series: List<Hour>, minutes: Int, age: Long = 0) =
            DepartureRules.rank(series, t, t - age, Ride(minutes = minutes), null).blockReason(0)
        assertNull(check(windy, 60))
        assertEquals(R.string.when_blocked, check(windy, 75))
        assertEquals(R.string.slot_refresh, check(hours, 30, 1800))
        assertEquals(R.string.when_unknown, check(hours.take(1), 90))
        assertEquals(R.string.when_unknown, check(listOf(hours.first().copy(wind = null)), 30))
    }

    @Test fun selectionUsesInstantAcrossDuplicateHoursAndWindowChanges() {
        val paris = ZoneId.of("Europe/Paris")
        assertEquals(Instant.ofEpochSecond(t).atZone(paris).hour, Instant.ofEpochSecond(t + 3600).atZone(paris).hour)
        assertEquals(1, hours.departureIndex(t + 3600))
        assertEquals(0, hours.departureIndex(0L, suggestion = 8))
        assertEquals(0, hours.drop(2).departureIndex(t + 3600))
        val selected = hours[37].time
        val day = hours.drop(29)
        assertEquals(8, day.departureIndex(selected, 29, 1))
        assertEquals(8, day.departureIndex(selected, 29, 2))
        assertEquals(2, day.departureIndex(0L, 29, 2))
        assertEquals(0, hours.take(24).departureIndex(selected))
        assertEquals(22, hours.drop(15).take(24).departureIndex(selected))
    }

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @Test fun mapFollowsBackgroundAndDisposesOnceOnNavigation() {
        val owner = Owner()
        val lifecycle = owner.lifecycle
        lifecycle.handleLifecycleEvent(ON_RESUME)
        val events = mutableListOf<androidx.lifecycle.Lifecycle.Event>()
        val dispose = lifecycle.bindTripMap { events.add(it) }
        lifecycle.handleLifecycleEvent(ON_STOP)
        lifecycle.handleLifecycleEvent(ON_RESUME)
        dispose()
        lifecycle.handleLifecycleEvent(ON_DESTROY)
        assertEquals(listOf(ON_START, ON_RESUME, ON_PAUSE, ON_STOP, ON_START, ON_RESUME,
            ON_PAUSE, ON_STOP, ON_DESTROY), events)
    }

    @Test fun mapDestroyedWithActivityOrRemovedWhilePaused() {
        for (last in listOf(ON_PAUSE, ON_STOP, ON_DESTROY)) {
            val owner = Owner()
            val lifecycle = owner.lifecycle
            val events = mutableListOf<androidx.lifecycle.Lifecycle.Event>()
            val dispose = lifecycle.bindTripMap { events.add(it) }
            lifecycle.handleLifecycleEvent(ON_RESUME)
            lifecycle.handleLifecycleEvent(last)
            dispose()
            assertEquals(listOf(ON_START, ON_RESUME, ON_PAUSE, ON_STOP, ON_DESTROY), events)
        }
    }
}
