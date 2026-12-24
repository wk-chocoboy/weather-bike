package fr.bikeweather

import android.app.Application
import androidx.annotation.StringRes
import java.util.Locale

/** Résolution hors Compose (calculs, modèles et rendu vidéo). Aucune Activity conservée. */
class BikeWeatherApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ApiUsage.init(this)
        installAppCheck()
        if (BuildConfig.DEBUG) {
            val legacy = getSharedPreferences("weather.relay", MODE_PRIVATE)
            if (legacy.contains("encrypted")) {
                legacy.edit().clear().apply()
                Thread {
                    runCatching {
                        java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                            .deleteEntry("weather.relay")
                    }
                }.start()
            }
        }
        Labels.read = resources::getString
    }
}

internal object Labels {
    lateinit var read: (Int) -> String
}

internal fun labelText(@StringRes id: Int, vararg args: Any): String {
    val pattern = Labels.read(id)
    return if (args.isEmpty()) pattern else pattern.format(Locale.FRANCE, *args)
}
