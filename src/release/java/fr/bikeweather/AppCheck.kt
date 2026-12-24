package fr.bikeweather

import androidx.compose.runtime.Composable
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

internal fun installAppCheck(context: android.content.Context) {
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        PlayIntegrityAppCheckProviderFactory.getInstance(), false
    )
}

@Composable
internal fun AppCheckDiagnostic() = Unit

internal const val relayHost = "https://bike-weather-api-prod.walid-kebbati.workers.dev/v1"

// Aucun compteur, stockage ou écran de test dans la variante distribuée.
@Suppress("UNUSED_PARAMETER")
internal fun countWeather(url: String) = Unit
@Suppress("UNUSED_PARAMETER")
internal fun countTile(host: String) = Unit
internal fun countAddress() = Unit
internal fun countRoute() = Unit
