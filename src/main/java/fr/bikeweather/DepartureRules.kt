package fr.bikeweather

import kotlin.math.*

// Seuils locaux de classement, sans modifier les règles vestimentaires.
internal object DepartureRules {
    const val horizon = 24
    const val coverage = horizon + 2 // Dernier départ + 3 h, fin exclue.
    const val freshnessSeconds = 1800L
    const val ideal = 85
    const val favorable = 70
    const val marginal = 50
    const val tolerance = 3
    const val meanWeight = .60
    const val rainPoints = 30
    const val windPoints = 20
    const val gustPoints = 10
    const val comfortPoints = 25
    const val lightPoints = 10
    const val airPoints = 5
    const val dangerWind = 35
    const val dangerGust = 45
    const val dangerRain = 5.0
    const val dangerCold = -5.0
    const val dangerHeat = 35.0
    const val ice = 1.0
    const val dangerAir = 80
    const val capRisk = 70
    const val capRain = 1.0
    const val capGust = 35
    const val capAir = 60
    const val calmGust = 25
    const val iceRisk = 30
    const val transitionPoints = 5
    const val nightPoints = 2
    private const val humidityLimit = 65
    private const val feelsWeight = .35
    private const val coolingStart = 15.0
    private const val coolingScale = 12.0
    private const val coolingLimit = 3.0
    const val weakWind = 10
    const val dryRisk = 15
    const val trace = .1
    private val riskScale = listOf(5 to rainPoints,15 to 27,30 to 22,50 to 15,70 to 8,90 to 3)
    private val rainScale = listOf(trace to rainPoints,.5 to 24,1.0 to 16,2.0 to 8)
    private val windScale = listOf(10 to windPoints,15 to 17,20 to 13,25 to 8,30 to 4)
    private val gustScale = listOf(14 to gustPoints,24 to 9,34 to 6,44 to 3)
    private val airScale = listOf(airPoints,4,2,0,0,0)
    private val thermal = listOf(-5.0 to 3, 0.0 to 12, 5.0 to 17, 10.0 to 22,
        15.0 to comfortPoints, 21.0 to comfortPoints, 25.0 to 20, 30.0 to 10, 35.0 to 0)
    private fun List<Pair<Int,Int>>.points(value: Int) = firstOrNull { value <= it.first }?.second ?: 0

    fun comfort(h: Hour, ride: Ride): Double {
        val temp = requireNotNull(h.temp)
        val effort = when (ride.effort) { Effort.HIGH -> 3; Effort.LOW -> -2; else -> 0 }
        val sensitivity = when (ride.sensitivity) { Sensitivity.COLD -> -2; Sensitivity.WARM -> 2; else -> 0 }
        // Le ressenti fournisseur inclut déjà le vent météo. Seul le supplément
        // dû au déplacement intervient par temps frais, sans supposer un cap.
        val wind = requireNotNull(h.wind)
        val extra = apparentWind(ride.speed, wind, 90.0) - wind
        val cooling = (extra / coolingScale).coerceAtMost(coolingLimit) * ((coolingStart-temp)/10).coerceIn(0.0,1.0)
        val humidity = if (h.feels == null && (h.humidity ?: 0) >= humidityLimit) (temp-25).coerceIn(0.0,3.0) else 0.0
        val adjusted = temp + ((h.feels ?: temp)-temp)*feelsWeight + effort + sensitivity - cooling + humidity
        val x = adjusted.coerceIn(thermal.first().first,thermal.last().first)
        val i = thermal.indexOfFirst { it.first >= x }.coerceAtLeast(1)
        val (a,low) = thermal[i-1]
        val (b,high) = thermal[i]
        return low + (high-low)*(x-a)/(b-a)
    }

    private fun hazard(h: Hour, air: Int?): Hazard? {
        val codes = listOfNotNull(h.code,h.intervalCode)
        return when {
            codes.any { it in 95..99 } -> Hazard.STORM
            codes.any { it in listOf(56,57,66,67) } -> Hazard.ICE
            (h.temp ?: 10.0) <= ice && (h.precipitation || (h.mm ?: 0.0)>0 ||
                codes.any { it in 51..86 } || (h.risk ?: 0)>=iceRisk) -> Hazard.ICE
            (h.gust ?: 0) >= dangerGust || (h.wind ?: 0) >= dangerWind -> Hazard.WIND
            (h.mm ?: 0.0) >= dangerRain -> Hazard.RAIN
            h.temp != null && (h.temp <= dangerCold || h.temp >= dangerHeat) -> Hazard.TEMP
            air != null && air > dangerAir -> Hazard.AIR
            else -> null
        }
    }

    private fun evaluate(hours: List<Hour>, index: Int, now: Long, ride: Ride, air: AirForecast?): DepartureRating {
        val start = max(now,hours[index].time)
        val end = start + ride.minutes * 60L
        val parts = hours.subList(index, hours.size).takeWhile { it.time < end }
        fun aqi(h: Hour) = air?.hours?.get(h.time)?.index?.takeIf { it >= 0 }
        parts.firstNotNullOfOrNull { hazard(it,aqi(it)) }?.let { return DepartureRating(hazard = it) }
        if (parts.last().time + 3600 < end || parts.zipWithNext().any { (a,b) -> b.time-a.time != 3600L })
            return DepartureRating()
        val mixed = parts.any { it.daylight == true } && parts.any { it.daylight == false }
        var capped = false
        var sum = 0.0
        var worst = 100.0
        var best = 0.0
        var missingAir = false
        for (h in parts) {
            val risk = h.risk ?: return DepartureRating()
            val mm = h.mm ?: return DepartureRating()
            val wind = h.wind ?: return DepartureRating()
            val gust = h.gust ?: return DepartureRating()
            if (h.temp == null || h.code == null || h.daylight == null || mm < 0 || wind < 0 || gust < 0)
                return DepartureRating()
            val aq = aqi(h)
            if (aq == null) missingAir = true
            if (risk > capRisk || mm >= capRain || gust >= capGust || (aq ?: 0) > capAir) capped = true
            val rain = min(riskScale.points(risk), rainScale.firstOrNull { mm < it.first }?.second ?: 0)
            val light = if (mixed) transitionPoints else if (h.daylight) lightPoints else nightPoints
            val points = rain + windScale.points(wind) + gustScale.points(gust) + comfort(h,ride) + light
            val score = if (aq == null) points * 100 / (100-airPoints) else points + airScale[airLevel(aq)]
            val seconds = min(end,h.time+3600) - max(start,h.time)
            sum += seconds * score
            worst = min(worst,score)
            best = max(best,score)
        }
        val raw = meanWeight * sum / (end-start) + (1-meanWeight) * worst
        return DepartureRating(if (capped) min(raw,favorable-1.0) else raw, best-worst, missingAir)
    }

    fun rank(hours: List<Hour>, now: Long, updated: Long, ride: Ride, air: AirForecast?,
             offset: Int = 0, count: Int = horizon): DeparturePlan {
        if (updated <= 0 || now-updated !in 0 until freshnessSeconds ||
            hours.isEmpty() || now !in hours.first().time until hours.first().time+3600)
            return DeparturePlan(emptyList(), stale = true)
        val ratings = (offset until minOf(hours.size, offset + count)).map { evaluate(hours,it,now,ride,air) }
        val peak = ratings.mapNotNull { it.score }.maxOrNull() ?: return DeparturePlan(ratings)
        val candidates = ratings.indices.filter { (ratings[it].score ?: 0.0) >= max(favorable.toDouble(),peak-tolerance) }
        val pick = candidates.minByOrNull { ratings[it].spread } ?: return DeparturePlan(ratings)
        var first = pick
        var last = pick
        while (first-1 in candidates) first--
        while (last+1 in candidates) last++
        val start = max(now,hours[offset + first].time)
        val finish = max(now,hours[offset + last].time) + ride.minutes*60L
        val window = hours.subList(offset + first, hours.size).takeWhile { it.time < finish }
        return DeparturePlan(ratings,pick,first..last,start,window.last().time+3600,
            dry = window.all { !it.precipitation && it.intervalCode !in 51..99 &&
                it.mm!! < trace && it.risk!! <= dryRisk },
            calm = window.all { it.wind!! <= weakWind && it.gust!! < calmGust })
    }
}

internal enum class Hazard { STORM, ICE, WIND, RAIN, TEMP, AIR }
internal data class DepartureRating(val score: Double? = null, val spread: Double = 0.0,
    val airMissing: Boolean = false, val hazard: Hazard? = null)
internal data class DeparturePlan(val ratings: List<DepartureRating>, val pick: Int? = null,
    val compatible: IntRange = IntRange.EMPTY, val start: Long = 0, val end: Long = 0,
    val dry: Boolean = false, val calm: Boolean = false, val stale: Boolean = false)

// L’instant Unix reste stable quand la fenêtre avance, y compris au changement d’heure.
// 0 suit « maintenant ». Une suggestion de la semaine reste locale tant qu’elle n’est pas choisie.
internal fun List<Hour>.departureIndex(chosen: Long?, offset: Int = 0, suggestion: Int? = null): Int {
    if (chosen == 0L && offset == 0) return 0
    return indexOfFirst { it.time == chosen }.takeIf { it >= 0 }
        ?: suggestion?.takeIf { it in indices } ?: 0
}
