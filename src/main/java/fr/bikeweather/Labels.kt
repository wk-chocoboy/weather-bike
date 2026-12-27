package fr.bikeweather

import android.app.Application
import androidx.core.content.edit
import androidx.annotation.StringRes
import java.util.Locale

/** Résolution hors Compose (calculs, modèles et rendu vidéo). Aucune Activity conservée. */
class BikeWeatherApp : Application() {
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        updateLanguage(newConfig)
    }

    private fun updateLanguage(config: android.content.res.Configuration) {
        uiLocale = displayLocale(config.locales[0])
    }

    override fun onCreate() {
        super.onCreate()
        installAppCheck(this)
        Thread { purgeStoryFiles(cacheDir, System.currentTimeMillis()) }.start()
        if (BuildConfig.DEBUG) {
            val legacy = getSharedPreferences("weather.relay", MODE_PRIVATE)
            if (legacy.contains("encrypted")) {
                legacy.edit { clear() }
                Thread {
                    runCatching {
                        java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                            .deleteEntry("weather.relay")
                    }
                }.start()
            }
        }
        updateLanguage(resources.configuration)
        Labels.read = resources::getString
    }
}

internal object Labels {
    lateinit var read: (Int) -> String
}

internal fun labelText(@StringRes id: Int, vararg args: Any): String {
    val pattern = Labels.read(id)
    return if (args.isEmpty()) pattern else pattern.format(uiLocale, *args)
}

@Volatile
internal var uiLocale: Locale = Locale.FRANCE
    private set

internal fun localPattern(pattern: String, locale: Locale): String =
    if (locale.language == "fr") pattern
    else pattern.replace("dd/MM/yyyy", "d MMM yyyy").replace("dd/MM", "d MMM")
        .replace("H 'h' mm", "HH:mm").replace("H 'h'", "HH:mm")

internal fun displayLocale(locale: Locale) = if (locale.language == "fr") Locale.FRANCE else Locale.UK
