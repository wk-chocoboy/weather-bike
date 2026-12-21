package fr.bikeweather

import kotlin.math.roundToInt

/** Le pager conserve un cran par heure. Près des bords, le ruban et le masque
 * se décalent ensemble pour remplir la marge sans ajouter de fausses heures. */
internal class DepartureLayout(width: Int, count: Int, minSlot: Float) {
    val slots = minOf(count, when {
        width >= minSlot * 5 -> 5
        width >= minSlot * 3 -> 3
        else -> 1
    })
    val slot = (width / slots).coerceAtLeast(1)
    val start = (width - slot) / 2
    val end = width - slot - start
    private val last = count - 1
    private val margin = (slots - 1) / 2f
    fun shift(page: Int, fraction: Float): Int {
        val x = page + fraction
        val first = (x - margin).coerceIn(0f, (last + 1 - slots).toFloat())
        return ((x - first - margin) * slot).roundToInt()
    }
}
