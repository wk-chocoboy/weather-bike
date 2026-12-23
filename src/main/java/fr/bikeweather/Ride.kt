package fr.bikeweather

import androidx.annotation.StringRes
import kotlin.math.*
import fr.bikeweather.Gear.*

enum class Effort(@StringRes private val titleRes: Int) {
    LOW(R.string.outfit_effort_low),
    NORMAL(R.string.outfit_effort_normal),
    HIGH(R.string.outfit_effort_high);

    val title get() = labelText(titleRes)
}

enum class Sensitivity(@StringRes private val titleRes: Int) {
    COLD(R.string.outfit_sensitive), NORMAL(R.string.outfit_normal), WARM(R.string.outfit_resistant);

    val title get() = labelText(titleRes)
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
    val mm: Double?, val code: Int?, val wetNow: Boolean = false, val daylight: Boolean? = null, val clouds: Int? = null,
    val intervalCode: Int? = null
) {
    val precipitation get() = wetNow || code in 51..99 || (mm ?: 0.0) >= 0.2
    val description get() = weatherDescription(code)
}

fun weatherDescription(code: Int?) = when (code) {
    0 -> labelText(R.string.weather_clear)
    1, 2 -> labelText(R.string.weather_breaks)
    3 -> labelText(R.string.weather_overcast)
    45, 48 -> labelText(R.string.weather_fog)
    56, 57, 66, 67 -> labelText(R.string.weather_freezing)
    in 71..77, 85, 86 -> labelText(R.string.weather_snow)
    in 95..99 -> labelText(R.string.weather_storm)
    in 51..55 -> labelText(R.string.weather_drizzle)
    in 61..65, in 80..82 -> labelText(R.string.weather_rain)
    else -> labelText(R.string.weather_partial)
}

/**
 * Norme de la vitesse relative en km/h. [angle] en degrés mesure l’écart entre le cap
 * et la provenance du vent. Sans itinéraire, les angles 0° et 180° bornent la plage affichée.
 */
fun apparentWind(speed: Int, wind: Int, angle: Double): Double =
    sqrt(max(0.0, speed * speed + wind * wind + 2.0 * speed * wind * cos(Math.toRadians(angle))))

enum class Gear(@StringRes private val labelRes: Int) {
    BASE(R.string.outfit_base), THERMAL(R.string.outfit_thermal),
    WINTER(R.string.outfit_winter), LONG(R.string.outfit_long), LIGHT(R.string.outfit_light),
    SHELL(R.string.outfit_shell), RAIN(R.string.outfit_rain),
    PANTS(R.string.outfit_pants), TIGHTS(R.string.outfit_tights), SHORTS(R.string.outfit_shorts),
    ARM(R.string.outfit_sleeves), LEG(R.string.outfit_leg_warmers), GLOVES(R.string.outfit_gloves),
    WARM_GLOVES(R.string.outfit_warm_gloves), RAIN_GLOVES(R.string.outfit_rain_gloves),
    THIN_GLOVES(R.string.outfit_thin_gloves), EARS(R.string.outfit_ears), CAP(R.string.outfit_cap),
    NECK(R.string.outfit_neck), SOCKS(R.string.outfit_socks), SHOES(R.string.outfit_shoes),
    RAIN_PANTS(R.string.outfit_rain_pants), MITTS(R.string.outfit_mitts);

    val label get() = labelText(labelRes)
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
    val air = if (wind == null) labelText(R.string.outfit_air_missing) else {
        val min = apparentWind(ride.speed, wind, 180.0).roundToInt()
        val max = apparentWind(ride.speed, wind, 0.0).roundToInt()
        if (min == max) labelText(R.string.outfit_apparent, max) else labelText(R.string.outfit_apparent_range, min, max)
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
        t <= 0 -> labelText(R.string.outfit_very_cold)
        cold -> labelText(R.string.outfit_cold)
        t < 10 -> labelText(R.string.outfit_cool_cold)
        t >= 27 && (h.humidity ?: 0) >= 65 -> labelText(R.string.outfit_hot_humid)
        t >= 25 -> labelText(R.string.outfit_hot)
        t >= 15 -> labelText(R.string.outfit_mild)
        else -> labelText(R.string.outfit_cool)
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
        if (hours.any { it.code in 95..99 }) add(labelText(R.string.outfit_warning_storm))
        if (hours.any { it.freezingRain() }) add(labelText(R.string.outfit_warning_ice))
        hours.mapNotNull { it.gust }.maxOrNull()?.takeIf { it >= 45 }?.let {
            add(labelText(R.string.outfit_warning_gusts, it))
        }
        when {
            rain -> add(labelText(R.string.outfit_tip_rain))
            packRain && !h.rainRisk() -> add(labelText(R.string.outfit_tip_later_rain))
            packRain -> add(labelText(R.string.outfit_tip_showers))
            cooling -> add(labelText(R.string.outfit_tip_cooling))
            SHELL in pack -> add(labelText(R.string.outfit_tip_wind))
            h.chilly() -> add(labelText(R.string.outfit_tip_cold))
            hard || light -> add(labelText(R.string.outfit_tip_hot))
            else -> add(labelText(R.string.outfit_tip_stop))
        }
        if (hours.any { it.risk == null }) add(labelText(R.string.outfit_warning_unknown))
        if (partial || later.any { it.temp == null }) add(labelText(R.string.outfit_warning_partial))
    }
    return Advice(comfort, air, wear, pack, optional, reasons.joinToString(" "))
}
