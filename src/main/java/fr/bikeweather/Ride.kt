package fr.bikeweather

import kotlin.math.*
import fr.bikeweather.Gear.*

enum class Effort(val title: String) { LOW("Léger"), NORMAL("Modéré"), HIGH("Intense") }

enum class Sensitivity(val title: String) {
    COLD("Frileux"), NORMAL("Moyenne"), WARM("Peu frileux")
}

/** Profil du trajet. [speed] est la vitesse moyenne déclarée en km/h et [minutes] la durée prévue. */
data class Ride(
    val speed: Int = 20, val effort: Effort = Effort.NORMAL,
    val minutes: Int = 30, val sensitivity: Sensitivity = Sensitivity.NORMAL
)

/**
 * Conditions du départ [time] en secondes Unix. Températures en °C, vent et rafales en km/h.
 * [risk] en % et [mm] en millimètres concernent l’heure qui commence à [time].
 * [wetNow] indique un cumul actuel positif dans la réponse météo, indépendamment du radar.
 */
data class Hour(
    val time: Long, val temp: Double?, val feels: Double?, val humidity: Int?,
    val wind: Int?, val direction: Int?, val gust: Int?, val risk: Int?,
    val mm: Double?, val code: Int?, val wetNow: Boolean = false, val daylight: Boolean? = null, val clouds: Int? = null
) {
    val precipitation get() = wetNow || code in 51..99 || (mm ?: 0.0) >= 0.2
    val description get() = weatherDescription(code)
}

fun weatherDescription(code: Int?) = when (code) {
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

/**
 * Norme de la vitesse relative en km/h. [angle] en degrés mesure l’écart entre le cap
 * et la provenance du vent. Sans itinéraire, les angles 0° et 180° bornent la plage affichée.
 */
fun apparentWind(speed: Int, wind: Int, angle: Double): Double =
    sqrt(max(0.0, speed * speed + wind * wind + 2.0 * speed * wind * cos(Math.toRadians(angle))))

enum class Gear(val label: String) {
    BASE("Sous-couche respirante"), THERMAL("Sous-couche thermique"),
    WINTER("Maillot isolant"), LONG("Manches longues"), LIGHT("Maillot léger"),
    SHELL("Coupe-vent"), RAIN("Imperméable"),
    PANTS("Pantalon long"), TIGHTS("Collant thermique"), SHORTS("Short"),
    ARM("Manchettes"), LEG("Jambières"), GLOVES("Gants longs"),
    WARM_GLOVES("Gants chauds"), RAIN_GLOVES("Gants chauds imperméables"),
    THIN_GLOVES("Gants fins"), EARS("Bandeau couvre-oreilles"), CAP("Sous-casque thermique"),
    NECK("Tour de cou"), SOCKS("Chaussettes chaudes"), SHOES("Surchaussures"),
    RAIN_PANTS("Surpantalon de pluie"), MITTS("Mitaines")
}

/**
 * [wear] au départ, [pack] pour une évolution possible et [optional] selon la sensibilité.
 * Une pièce ne figure que dans un groupe. Un coupe-vent porté peut précéder une veste de pluie emportée.
 */
data class Advice(
    val comfort: String, val air: String, val wear: List<Gear>,
    val pack: List<Gear>, val optional: List<Gear>, val reason: String
)

// Les prévisions horaires restent celles du point de départ. Le dernier créneau
// est inclus uniquement si le trajet se poursuit après son début.
fun Forecast.outfit(h: Hour, ride: Ride, now: Long): Advice? {
    val end = maxOf(now, h.time) + ride.minutes * 60L
    val later = hours.filter { it.time > h.time && it.time < end }
    return recommend(h, ride, later, end > hours.last().time + 3600)
}

private fun Hour.rainRisk() = precipitation || (risk ?: 0) >= 30
private fun Hour.freezingRain() = code in listOf(56, 57, 66, 67)

// Le ressenti fournisseur peut renforcer la protection par temps frais.
// Ne pas y soustraire une seconde correction liée au vent apparent.
private fun Hour.chilly() = temp != null && temp < 13 && (feels ?: temp) < 6
private fun Hour.exposed() = (wind ?: 0) >= 25 || (gust ?: 0) >= 45

/**
 * Règles expérimentales locales. Renvoie null sans température de l’air au départ.
 * [later] contient les créneaux suivants du trajet et complète les protections et alertes.
 * [partial] signale que la fin du trajet dépasse les prévisions. Aucun accès réseau ici.
 */
fun recommend(h: Hour, ride: Ride, later: List<Hour> = emptyList(), partial: Boolean = false): Advice? {
    val t = h.temp ?: return null
    val wind = h.wind
    val air = if (wind == null) "Vent apparent indisponible" else {
        val min = apparentWind(ride.speed, wind, 180.0).roundToInt()
        val max = apparentWind(ride.speed, wind, 0.0).roundToInt()
        if (min == max) "Vent apparent $max km/h" else "Vent apparent $min à $max km/h selon le cap"
    }
    val easy = ride.effort == Effort.LOW
    val hard = ride.effort == Effort.HIGH
    val sensitive = ride.sensitivity == Sensitivity.COLD
    val longRide = ride.minutes >= 60
    val exposed = ride.speed >= 28 || h.exposed()
    val cold = t < 6 || (t < 10 && (easy || exposed || sensitive))
    val winter = t < 6 || (t < 10 && (sensitive || easy && h.chilly()))
    val insulated = cold || h.chilly() && !hard
    val light = t >= 19 || (t >= 16 && (hard || !easy && !sensitive))
    val modular = light && t < 19 && !hard
    // Par temps doux, la probabilité seule conduit à emporter la veste.
    // Le code météo ou un cumul significatif peut la faire porter dès le départ.
    val rain = h.precipitation || (t < 16 && (h.risk ?: 0) >= 60)
    val laterRain = later.any { it.rainRisk() }
    val packRain = !rain && (h.rainRisk() || laterRain)
    val cooling = later.any { it.temp != null && it.temp < t && (it.temp < 13 || it.chilly()) }
    val shell = !rain && (t < 6 || t < 13 && (!hard || exposed))
    val comfort = when {
        t <= 0 -> "Très froid"
        cold -> "Froid"
        t < 10 -> "Frais à froid"
        t >= 27 && (h.humidity ?: 0) >= 65 -> "Chaud et humide"
        t >= 25 -> "Chaud"
        t >= 15 -> "Doux"
        else -> "Frais"
    }

    val wear = buildList {
        when {
            insulated -> add(THERMAL)
            t < 10 && !hard -> add(BASE)
        }
        add(when { winter -> WINTER; light -> LIGHT; else -> LONG })
        if (modular && ride.sensitivity != Sensitivity.WARM) add(ARM)
        if (rain) add(RAIN) else if (shell) add(SHELL)
        add(when { winter -> TIGHTS; light -> SHORTS; else -> PANTS })
        if (modular && ride.sensitivity != Sensitivity.WARM) add(LEG)
        when {
            rain && t < 10 -> add(RAIN_GLOVES)
            cold || h.chilly() -> add(WARM_GLOVES)
            t < 15 -> add(GLOVES)
            t < 19 && sensitive -> add(THIN_GLOVES)
        }
        if (t < 10 || h.chilly()) {
            add(if (winter) CAP else EARS)
            add(SOCKS)
        }
        if (winter || sensitive && t < 13) add(NECK)
        if (t < 15 && (rain || longRide && t < 10 || sensitive && t < 10)) add(SHOES)
        if (rain && t < 16 && easy) add(RAIN_PANTS)
    }
    val pack = buildList {
        if (packRain) add(RAIN)
        if (!rain && !packRain && !shell &&
            (t < 13 || exposed && t < 19 || cooling || later.any { it.exposed() && (it.temp ?: t) < 19 })) {
            add(SHELL)
        }
        if (later.any { it.rainRisk() && (it.temp ?: t) < 16 } && SHOES !in wear) add(SHOES)
        if (cooling) {
            if (SHORTS in wear && LEG !in wear) add(LEG)
            if (LIGHT in wear && ARM !in wear) add(ARM)
            if (t >= 15 && THIN_GLOVES !in wear) add(GLOVES)
            if (t >= 10 && later.any { (it.temp ?: t) < 10 }) {
                if (EARS !in wear) add(EARS)
                if (SOCKS !in wear) add(SOCKS)
            }
        }
    }
    // Évaluer les options en dernier pour ne pas répéter une protection déjà prévue.
    val optional = buildList {
        if (rain && t < 16 && RAIN_PANTS !in wear) add(RAIN_PANTS)
        if (ride.sensitivity != Sensitivity.WARM) {
            if (t < 13 && NECK !in wear) add(NECK)
            if (t < 13 && SHOES !in wear && SHOES !in pack) add(SHOES)
            if (t >= 15 && t < 19 && THIN_GLOVES !in wear && GLOVES !in pack) add(THIN_GLOVES)
        }
        if (light && t < 19) {
            if (ARM !in wear && ARM !in pack) add(ARM)
            if (LEG !in wear && LEG !in pack) add(LEG)
        }
        if (t >= 19 && GLOVES !in pack) add(MITTS)
    }
    val hours = listOf(h) + later
    val reasons = buildList {
        if (hours.any { it.code in 95..99 }) add("Orage prévu, envisage de décaler ton départ.")
        if (hours.any { it.freezingRain() }) add("Attention au risque de verglas.")
        hours.mapNotNull { it.gust }.maxOrNull()?.takeIf { it >= 45 }?.let {
            add("Rafales de $it km/h, prudence sur les portions exposées.")
        }
        when {
            rain -> add("Garde une couche respirante sous la veste de pluie.")
            packRain && !h.rainRisk() -> add("Pluie possible plus tard sur le trajet.")
            packRain -> add("Averses possibles, emporte une veste compacte.")
            cooling -> add("La température pourrait baisser pendant le trajet.")
            SHELL in pack -> add("Garde le coupe-vent à portée de main pour les portions exposées.")
            h.chilly() -> add("Le ressenti est bas, protège tes mains et tes pieds.")
            hard || light -> add("Favorise l’aération pour évacuer la transpiration.")
            else -> add("Retire une couche à l’arrêt si tu as trop chaud.")
        }
        if (hours.any { it.risk == null }) add("Risque de pluie inconnu sur au moins un créneau.")
        if (partial || later.any { it.temp == null }) add("Prévisions partielles pour la durée choisie.")
    }
    return Advice(comfort, air, wear, pack, optional, reasons.joinToString(" "))
}
