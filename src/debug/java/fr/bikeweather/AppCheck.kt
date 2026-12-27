package fr.bikeweather

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.*
import kotlinx.coroutines.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

internal fun installAppCheck(context: android.content.Context) {
    ApiUsage.init(context)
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
                withContext(Dispatchers.IO) { checkAccess() }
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
    var show by remember { mutableStateOf(false) }
    TextButton(onClick = { show = true }) { Text(stringResource(R.string.api_usage)) }
    if (show) AlertDialog(onDismissRequest = { show = false },
        title = { Text(stringResource(R.string.api_usage)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (month in listOf(false, true)) {
                    SectionLabel(stringResource(if (month) R.string.api_month else R.string.tab_today))
                    Text(ApiUsage.summary(month), fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                }
                Caption(stringResource(R.string.api_note))
            }
        }, confirmButton = {
            TextButton(onClick = { show = false }) { Text(stringResource(R.string.action_close)) }
        })
}

internal const val relayHost = "https://bike-weather-api-dev.walid-kebbati.workers.dev/v1"

private suspend fun checkAccess() = with(TripRelay) {
    authorized {
        if (!org.json.JSONObject(call(post(it, "check", org.json.JSONObject()))).optBoolean("ok")) throw Unavailable(403)
    }
}
