package fr.bikeweather

import androidx.compose.runtime.Composable
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

internal fun installAppCheck() {
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        PlayIntegrityAppCheckProviderFactory.getInstance(), false
    )
}

@Composable
internal fun AppCheckDiagnostic() = Unit

internal const val relayHost = ""
