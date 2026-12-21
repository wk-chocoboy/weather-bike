package fr.bikeweather

import fr.bikeweather.Gear.*

internal data class RideScene(val top: Gear, val bottom: Gear, val wind: Int, val rain: Int, val sky: Int) {
    // Les fragments contiennent des tableaux de calques, ordonnés du premier plan au fond.
    fun json(read: (String) -> String): String {
        val parts = listOf(top.name, bottom.name, "fx_${wind}_$rain", "sky_${wind}_$sky")
        val layers = parts.map { read(it).trim().removeSurrounding("[", "]") }
            .filter { it.isNotBlank() }.joinToString(",")
        return """{"v":"5.9.6","fr":30,"ip":0,"op":60,"w":723,"h":582,"assets":[],"layers":[$layers]}"""
    }
}

internal fun Hour.scene(wear: List<Gear>): RideScene {
    val top = when {
        RAIN in wear -> RAIN
        SHELL in wear -> SHELL
        WINTER in wear -> WINTER
        LIGHT in wear -> if (ARM in wear) ARM else LIGHT
        else -> LONG
    }
    val bottom = when {
        RAIN_PANTS in wear -> RAIN_PANTS
        TIGHTS in wear -> TIGHTS
        SHORTS in wear -> if (LEG in wear) LEG else SHORTS
        else -> PANTS
    }
    val air = when {
        (wind ?: 0) >= 25 || (gust ?: 0) >= 45 -> 2
        (wind ?: 0) >= 15 || (gust ?: 0) >= 30 -> 1
        else -> 0
    }
    val rain = when {
        !precipitation || code in 71..77 || code == 85 || code == 86 -> 0
        (mm ?: 0.0) >= 4 || code == 65 || code == 82 -> 3
        (mm ?: 0.0) >= 1 || code == 55 || code == 63 || code == 81 -> 2
        else -> 1
    }
    val cover = clouds ?: when (code) { 0 -> 0; 1 -> 25; 2 -> 55; else -> 90 }
    val sky = when {
        rain > 0 -> 4
        daylight == false -> if (cover >= 48) 3 else 5
        cover >= 75 -> 3
        cover >= 48 -> 2
        cover >= 15 -> 1
        else -> 0
    }
    return RideScene(top, bottom, air, rain, sky)
}
