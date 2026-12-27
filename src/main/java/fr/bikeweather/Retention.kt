package fr.bikeweather

import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.File

private const val SIX_HOURS = 21600L

internal fun isLegacyPosition(values: Map<String, *>) = values["name"] in listOf("Ma position", "My location")

internal fun expiredLocation(values: Map<String, *>, clock: Long): Boolean {
    // Avant 0.1.38, une position ponctuelle ne portait que le libellé de la langue active.
    val locatedAt = when {
        "locatedAt" in values -> values["locatedAt"]
        isLegacyPosition(values) -> values["time"]
        else -> return false
    }
    return locatedAt !is Long || locatedAt <= 0L || clock - locatedAt !in 0 until SIX_HOURS
}

internal fun SharedPreferences.removeLocation() = edit {
    for (key in listOf("name", "lat", "lon", "locatedAt", "raw", "time", "air", "airTime")) remove(key)
}

internal fun SharedPreferences.pruneForecasts(clock: Long) {
    val values = all
    fun expired(key: String) = (values[key] as? Long)?.let { clock - it !in 0..SIX_HOURS } ?: true
    if (expired("time") && ("raw" in values || "time" in values)) edit { remove("raw").remove("time") }
    if (expired("airTime") && ("air" in values || "airTime" in values)) edit { remove("air").remove("airTime") }
}

internal fun purgeStoryFiles(root: File, clockMillis: Long) {
    val cutoff = clockMillis - 86_400_000L
    fun purge(dir: File, prefix: String, suffix: String) {
        dir.listFiles()?.forEach {
            if (it.name.startsWith(prefix) && it.name.endsWith(suffix) && it.isFile &&
                it.lastModified() in 1 until cutoff) it.delete()
        }
    }
    purge(File(root, "story-camera"), "photo_", ".jpg")
    purge(File(root, "story"), "BW_", ".mp4")
    purge(root, "BW_", ".png")
}
