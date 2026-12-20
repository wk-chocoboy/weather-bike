package fr.bikeweather

import kotlin.math.*

// Couleurs ARGB en fonction de l’intensité moyenne en mm/h.
private val rates = doubleArrayOf(0.0, 0.08, 0.4, 1.0, 3.0, 8.0, 15.0)
private val colors = intArrayOf(0, 0x6097f1ff, 0x9950d5ff.toInt(), 0xaf299ef8.toInt(),
    0xbc3658d7.toInt(), 0xc47138bf.toInt(), 0xd3c72b86.toInt())
private const val UNKNOWN = 0x99848590.toInt()

private fun blend(a: Int, b: Int, fraction: Double): Int {
    fun channel(shift: Int): Int {
        val x = (a ushr shift) and 255
        val y = (b ushr shift) and 255
        return (x + (y - x) * fraction).roundToInt() shl shift
    }
    return channel(24) or channel(16) or channel(8) or channel(0)
}

fun rainColor(mm: Double?, minutes: Int): Int {
    if (mm == null) return UNKNOWN
    val rate = mm * 60 / minutes
    if (rate <= 0) return 0
    for (i in 1..rates.lastIndex) {
        if (rate <= rates[i]) {
            val t = (rate - rates[i - 1]) / (rates[i] - rates[i - 1])
            val from = if (i == 1) colors[i] and 0xffffff else colors[i - 1]
            return blend(from, colors[i], t)
        }
    }
    return colors.last()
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

fun RainInterval.pixels(): IntArray {
    val pixels = IntArray(IMAGE_SIDE * IMAGE_SIDE)
    if (amounts.all { it == 0.0 }) return pixels
    val minutes = ((end - start) / 60).toInt()
    val kernel = weights
    val totals = DoubleArray(pixels.size)
    val known = DoubleArray(pixels.size)
    val missing = DoubleArray(pixels.size)
    for ((id, mm) in amounts.withIndex()) {
        val cx = id % SIDE * SCALE + SCALE / 2
        val cy = id / SIDE * SCALE + SCALE / 2
        for (y in max(0, cy - kernel.lastIndex)..min(IMAGE_SIDE - 1, cy + kernel.lastIndex)) {
            val row = kernel[abs(y - cy)]
            for (x in max(0, cx - kernel.lastIndex)..min(IMAGE_SIDE - 1, cx + kernel.lastIndex)) {
                val weight = row[abs(x - cx)]
                val i = y * IMAGE_SIDE + x
                if (mm == null) missing[i] += weight
                else {
                    totals[i] += weight * mm
                    known[i] += weight
                }
            }
        }
    }
    for (i in pixels.indices) {
        val color = if (known[i] == 0.0) UNKNOWN else {
            val rain = rainColor(totals[i] / known[i], minutes)
            if (missing[i] == 0.0) rain
            else blend(rain, UNKNOWN, missing[i] / (known[i] + missing[i]))
        }
        // Fondu sur les deux derniers kilomètres de la zone couverte.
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
