package fr.bikeweather

import androidx.compose.material3.*
import kotlinx.coroutines.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

internal fun installAppCheck() {
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        DebugAppCheckProviderFactory.getInstance(), false
    )
}

@Composable
internal fun AppCheckDiagnostic() {
    var status by remember { mutableIntStateOf(0) }
    TextButton(enabled = status != R.string.check_pending, onClick = {
        status = R.string.check_pending
        FirebaseAppCheck.getInstance().getAppCheckToken(true).addOnCompleteListener {
            status = if (it.isSuccessful) R.string.check_valid else R.string.check_failed
        }
    }) { Text(stringResource(R.string.check_firebase)) }
    val scope = rememberCoroutineScope()
    TextButton(enabled = status != R.string.check_pending, onClick = {
        status = R.string.check_pending
        scope.launch {
            status = try {
                withContext(Dispatchers.IO) { TripRelay.checkAccess() }
                R.string.relay_ok
            } catch (e: CancellationException) {
                throw e
            } catch (e: Unavailable) {
                when (e.status) {
                    401, 403 -> R.string.error_route_denied
                    429 -> R.string.error_route_quota
                    else -> R.string.relay_down
                }
            } catch (_: Exception) {
                R.string.relay_down
            }
        }
    }) { Text(stringResource(R.string.relay_check)) }
    if (status != 0) Text(stringResource(status))
}

internal const val relayHost = "https://bike-weather-api-dev.walid-kebbati.workers.dev/v1"
