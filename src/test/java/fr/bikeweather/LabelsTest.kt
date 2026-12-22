package fr.bikeweather

import org.junit.Assert.*
import org.junit.Test

class LabelsTest : ResourceFixture() {
    @Test fun avatarLinksAreIndependentlyAddressable() {
        assertNotEquals(R.string.today_avatar_link, R.string.trip_avatar_link)
        assertTrue(labelText(R.string.today_avatar_link).isNotBlank())
        assertTrue(labelText(R.string.trip_avatar_link).isNotBlank())
    }

    @Test fun forecastAndExportFormatsKeepUnitsAndPercents() {
        assertEquals("85 %", labelText(R.string.common_percent, 85))
        assertEquals("Pluie 85 % · Vent 12 km/h", labelText(R.string.story_conditions,
            labelText(R.string.common_percent, 85), labelText(R.string.common_speed, 12)))
        assertEquals("Préparation 0,5 s · Vidéo 3,5 s", labelText(R.string.story_timings, 0.5, 3.5))
        assertEquals("1 h 05", labelText(R.string.trip_duration, 1, 5))
    }

    @Test fun everyGearAndLevelHasAText() {
        assertTrue(Gear.entries.all { it.label.isNotBlank() })
        assertTrue(Effort.entries.all { it.title.isNotBlank() })
        assertTrue(Sensitivity.entries.all { it.title.isNotBlank() })
        assertTrue(Pollutant.entries.all { it.label.isNotBlank() && it.symbol.isNotBlank() })
    }
}
