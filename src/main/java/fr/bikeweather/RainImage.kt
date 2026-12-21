package fr.bikeweather

import kotlin.math.*

// Couleurs ARGB en fonction de l’intensité moyenne en mm/h.
val rainBands = listOf(0.06, 0.3, 0.7, 1.5, 3.0, 8.0, 15.0)
private val colors = intArrayOf(0xc29dffff.toInt(), 0xc94de0ff.toInt(), 0xcf29afff.toInt(),
    0xd61578eb.toInt(), 0xdb2643c5.toInt(), 0xe07532bc.toInt(), 0xe6cd2985.toInt())
private const val UNKNOWN = 0xb097734f.toInt()

private fun blend(a: Int, b: Int, fraction: Double): Int {
    fun channel(shift: Int): Int {
        val x = (a ushr shift) and 255
        val y = (b ushr shift) and 255
        return (x + (y - x) * fraction).roundToInt() shl shift
    }
    return channel(24) or channel(16) or channel(8) or channel(0)
}

/**
 * Convertit un cumul [mm] sur [minutes] en intensité moyenne horaire.
 * Les mêmes couleurs peuvent ainsi servir aux pas de 15, 30 et 60 minutes.
 */
fun rainColor(mm: Double?, minutes: Int): Int {
    if (mm == null) return UNKNOWN
    val rate = mm * 60 / minutes
    // Aplats séparés par un court dégradé pour lisser uniquement les contours.
    for (i in rainBands.indices) {
        val ratio = rate / rainBands[i]
        val before = if (i == 0) 0 else colors[i - 1]
        if (ratio <= 0.88) return before
        if (ratio < 1.0) {
            val t = (ratio - 0.88) / 0.12
            return blend(if (i == 0) colors[0] and 0xffffff else before, colors[i], t)
        }
    }
    return colors.last()
}

private fun skyColor(cover: Double): Int {
    val green = 0x9a386518.toInt()
    val grey = 0x96928f94.toInt()
    val silver = 0x9bbdbcc1.toInt()
    return if (cover < 80) blend(green, grey, ((cover - 25) / 55).coerceIn(0.0, 1.0))
        else blend(grey, silver, ((cover - 80) / 20).coerceIn(0.0, 1.0))
}

private const val SCALE = 25
const val IMAGE_SIDE = SIDE * SCALE
private const val RADIUS = 1.65

// Noyau radial de Wendland. Les poids sont positifs et s’annulent progressivement
// à la limite du voisinage. La géométrie reste identique pour les 96 images.
private val weights by lazy {
    val span = ceil(SCALE * RADIUS).toInt()
    Array(span) { y ->
        DoubleArray(span) { x ->
            val r = (hypot(x.toDouble(), y.toDouble()) / (SCALE * RADIUS)).coerceAtMost(1.0)
            (1 - r).pow(4) * (1 + 4 * r)
        }
    }
}

/**
 * Produit une image ARGB de la prévision. Accumuler séparément les poids connus et absents
 * permet d’indiquer les lacunes même après le lissage. [area] est nécessaire au raccord HD.
 */
fun RainInterval.pixels(area: Area? = null): IntArray {
    val pixels = IntArray(IMAGE_SIDE * IMAGE_SIDE)
    if (hd == null && clouds.all { it == null } && amounts.all { it == 0.0 }) return pixels
    val minutes = ((end - start) / 60).toInt()
    val kernel = weights
    val totals = DoubleArray(pixels.size)
    val known = DoubleArray(pixels.size)
    val missing = DoubleArray(pixels.size)
    val cloudTotals = DoubleArray(pixels.size)
    val cloudWeights = DoubleArray(pixels.size)
    for ((id, mm) in amounts.withIndex()) {
        val cloud = clouds.getOrNull(id)
        val cx = id % SIDE * SCALE + SCALE / 2
        val cy = id / SIDE * SCALE + SCALE / 2
        for (y in max(0, cy - kernel.lastIndex)..min(IMAGE_SIDE - 1, cy + kernel.lastIndex)) {
            val row = kernel[abs(y - cy)]
            for (x in max(0, cx - kernel.lastIndex)..min(IMAGE_SIDE - 1, cx + kernel.lastIndex)) {
                val weight = row[abs(x - cx)]
                val i = y * IMAGE_SIDE + x
                if (cloud != null) {
                    cloudTotals[i] += weight * cloud
                    cloudWeights[i] += weight
                }
                if (mm == null) missing[i] += weight
                else {
                    totals[i] += weight * mm
                    known[i] += weight
                }
            }
        }
    }
    hd?.applyTo(requireNotNull(area), totals, known, missing)
    for (i in pixels.indices) {
        val color = if (known[i] == 0.0) UNKNOWN else {
            val rain = rainColor(totals[i] / known[i], minutes)
            val sky = if (cloudWeights[i] > 0) skyColor(cloudTotals[i] / cloudWeights[i]) else 0
            val weather = when {
                sky == 0 -> rain
                rain == 0 -> sky
                else -> blend(sky, rain, ((rain ushr 24) / 194.0).coerceAtMost(1.0))
            }
            if (missing[i] == 0.0) weather
            else blend(weather, UNKNOWN, missing[i] / (known[i] + missing[i]))
        }
        // Fondu sur la dernière demi-maille.
        val x = i % IMAGE_SIDE
        val y = i / IMAGE_SIDE
        val fade = SCALE / 2
        val dx = minOf(x, IMAGE_SIDE - 1 - x, fade)
        val dy = minOf(y, IMAGE_SIDE - 1 - y, fade)
        val alpha = (color ushr 24) * dx * dy / (fade * fade)
        pixels[i] = (alpha shl 24) or (color and 0xffffff)
    }
    return pixels
}
