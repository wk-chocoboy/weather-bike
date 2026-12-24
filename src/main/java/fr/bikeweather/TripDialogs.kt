package fr.bikeweather

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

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
        if (busy || query.trim().length !in 3..160) return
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
                OutlinedTextField(query, { query = it.take(160); results = emptyList(); feedback = "" },
                    Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, label = { Text(stringResource(R.string.trip_address)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }))
                Button(::search, Modifier.fillMaxWidth(), enabled = !busy && query.trim().length in 3..160) {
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
