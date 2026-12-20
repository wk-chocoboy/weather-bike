package fr.bikeweather

import kotlin.math.*

enum class Effort(val title: String) { LOW("Léger"), NORMAL("Modéré"), HIGH("Intense") }

data class Ride(val speed: Int = 20, val effort: Effort = Effort.NORMAL)
data class Hour(
    val time: Long, val temp: Double?, val feels: Double?, val humidity: Int?,
    val wind: Int?, val direction: Int?, val gust: Int?, val risk: Int?,
    val mm: Double?, val code: Int?, val wetNow: Boolean = false, val daylight: Boolean? = null
) {
    val precipitation get() = wetNow || code in 51..99 || (mm ?: 0.0) >= 0.2
    val description get() = when (code) {
        0 -> "Ciel dégagé"
        1, 2 -> "Éclaircies"
        3 -> "Couvert"
        45, 48 -> "Brouillard"
        56, 57, 66, 67 -> "Pluie verglaçante"
        in 71..77, 85, 86 -> "Neige"
        in 95..99 -> "Orage"
        in 51..55 -> "Bruine"
        in 61..65, in 80..82 -> "Pluie"
        else -> "Météo partielle"
    }
}

fun apparentWind(speed: Int, wind: Int, angle: Double): Double =
    sqrt(max(0.0, speed * speed + wind * wind + 2.0 * speed * wind * cos(Math.toRadians(angle))))

data class Advice(
    val comfort: String, val air: String, val top: String, val legs: String,
    val hands: String?, val reason: String, val waterproof: Boolean
)

// Seuils de confort expérimentaux. La température ressentie météo n'est jamais corrigée une seconde fois.
fun recommend(h: Hour, ride: Ride): Advice? {
    val t = h.temp ?: return null
    val wind = h.wind
    val air = if (wind == null) "Vent apparent indisponible" else {
        val min = apparentWind(ride.speed, wind, 180.0).roundToInt()
        val max = apparentWind(ride.speed, wind, 0.0).roundToInt()
        if (min == max) "Vent apparent $max km/h" else "Vent apparent $min à $max km/h selon le cap"
    }
    val fast = ride.speed >= 28 || (wind ?: 0) >= 25
    val cold = t < 6 || (t < 10 && (ride.effort == Effort.LOW || fast))
    val warm = t >= 19 || (t >= 16 && ride.effort == Effort.HIGH)
    val cover = h.precipitation || (h.risk ?: 0) >= 60
    val comfort = when {
        t <= 0 -> "Très froid"
        cold -> "Froid"
        t < 10 -> "Frais à froid"
        t >= 27 && (h.humidity ?: 0) >= 65 -> "Chaud et humide"
        t >= 25 -> "Chaud"
        warm || t >= 15 -> "Doux"
        else -> "Frais"
    }
    val top = when {
        cover -> "Imperméable"
        warm -> "Maillot léger"
        t < 13 || fast -> "Coupe-vent"
        else -> "Manches longues"
    }
    val reasons = buildList {
        when (h.code) {
            in 95..99 -> add("Orage prévu, envisage de décaler ton départ.")
            56, 57, 66, 67 -> add("Attention au risque de verglas.")
        }
        if ((h.gust ?: 0) >= 45) add("Rafales de ${h.gust} km/h, prudence sur les portions exposées.")
        when {
            cover -> add("Précipitations possibles, privilégie une veste imperméable respirante.")
            (h.risk ?: 0) >= 30 -> add("Averses possibles, emporte une protection légère.")
            h.risk == null -> add("Risque de pluie inconnu.")
            top == "Coupe-vent" -> add("Le vent peut te refroidir, surtout de face.")
        }
        when {
            cold -> add("Ajoute une sous-couche thermique et protège tes oreilles.")
            ride.effort == Effort.HIGH || warm -> add("Favorise l’aération pour évacuer la transpiration.")
            t < 10 -> add("Protège aussi tes oreilles.")
            else -> add("Choisis une couche respirante facile à retirer.")
        }
    }
    return Advice(comfort, air, top, if (warm) "Short" else "Pantalon long",
        when { cold -> "Gants chauds"; t < 15 -> "Gants longs"; else -> null },
        reasons.joinToString(" "), cover)
}
