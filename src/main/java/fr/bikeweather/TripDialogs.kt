package fr.bikeweather

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.*

/** La saisie secrète n’entre ni dans l’état sauvegardé Android, ni dans les captures. */
@Composable
internal fun KeyDialog(model: TripModel, close: () -> Unit) {
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var value by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val valid = value.isNotBlank() && value.all { it.code in 33..126 }
    fun save(secret: String) {
        saving = true
        scope.launch {
            try {
                model.saveKey(secret)
                close()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
                saving = false
            }
        }
    }
    AlertDialog(onDismissRequest = { if (!saving) close() },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(stringResource(R.string.trip_key_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Caption(stringResource(R.string.trip_key_help))
                TextButton({ uri.openUri("https://openrouteservice.org/sign-up/") }) { Text(stringResource(R.string.trip_key_site)) }
                OutlinedTextField(value, { value = it.trim() }, Modifier.fillMaxWidth(), enabled = !saving,
                    label = { Text(if (model.configured) stringResource(R.string.trip_key_new) else stringResource(R.string.trip_key_label)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (value.isNotEmpty() && !valid) Caption(stringResource(R.string.trip_key_format))
                if (error) Text(stringResource(R.string.error_key), color = MaterialTheme.colorScheme.error)
                if (model.configured) TextButton({ save("") }, enabled = !saving) { Text(stringResource(R.string.trip_key_remove)) }
            }
        },
        confirmButton = { Button({ save(value) }, enabled = valid && !saving) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(close, enabled = !saving) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable
internal fun AddressDialog(model: TripModel, start: Boolean, current: Place, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf(emptyList<Place>()) }
    var feedback by remember { mutableStateOf("") }
    fun choose(place: Place) {
        model.choose(start, place)
        close()
    }
    fun search() {
        if (busy || query.trim().length < 2) return
        busy = true
        results = emptyList()
        feedback = ""
        scope.launch {
            try {
                results = model.search(query)
                if (results.isEmpty()) feedback = labelText(R.string.error_no_address)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                feedback = routingError(e)
            } finally { busy = false }
        }
    }
    AlertDialog(onDismissRequest = close, title = { Text(if (start) stringResource(R.string.common_departure) else stringResource(R.string.common_arrival), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it; results = emptyList(); feedback = "" },
                    Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, label = { Text(stringResource(R.string.trip_address)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }))
                Button(::search, Modifier.fillMaxWidth(), enabled = !busy && query.trim().length >= 2) {
                    Text(if (busy) stringResource(R.string.action_searching) else stringResource(R.string.action_search))
                }
                if (feedback.isNotBlank()) Text(feedback)
                for (p in results) {
                    HorizontalDivider()
                    Text(p.name, Modifier.fillMaxWidth().clickable { choose(p) }.padding(vertical = 10.dp))
                }
                if (results.isEmpty() && !busy) {
                    Caption(stringResource(R.string.trip_last_place))
                    OutlinedButton({ choose(current) }, Modifier.fillMaxWidth()) { Text(current.name) }
                    Caption(stringResource(R.string.trip_privacy))
                }
            }
        }, confirmButton = { TextButton(close) { Text(stringResource(R.string.action_close)) } })
}
