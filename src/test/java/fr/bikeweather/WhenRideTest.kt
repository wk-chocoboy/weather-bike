package fr.bikeweather

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class WhenRideTest : ResourceFixture() {
    @Test fun gradeAndShownScoreAgreeAtBoundaries() {
        for ((value,grade) in listOf(49.9 to DepartureGrade.BAD,50.0 to DepartureGrade.FAIR,
            69.99 to DepartureGrade.FAIR,70.0 to DepartureGrade.GOOD,
            84.9 to DepartureGrade.GOOD,85.0 to DepartureGrade.IDEAL)) {
            val rating = DepartureRating(value)
            assertEquals(grade,rating.grade())
            assertEquals(value.toInt(),rating.displayScore())
        }
        assertEquals(DepartureGrade.UNKNOWN,DepartureRating().grade())
        for (hazard in Hazard.entries) {
            val blocked = DepartureRating(hazard=hazard)
            assertEquals(DepartureGrade.DANGER,blocked.grade())
            assertNull(blocked.displayScore())
        }
    }

    @Test fun labelsUsePlaceDateAndLocalClock() {
        val now = Instant.parse("2026-03-28T22:00:00Z").epochSecond
        val paris = ZoneId.of("Europe/Paris")
        assertEquals("23 h",comparisonTime(now,now,paris))
        assertEquals("23:30",comparisonTime(now+1800,now,paris))
        assertEquals("Demain · 3 h",comparisonTime(now+10800,now,paris))
    }
}
