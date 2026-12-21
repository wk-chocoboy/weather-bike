package fr.bikeweather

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
        title = { Text("Clé openrouteservice") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Caption("Utilise ta clé personnelle Standard pour les adresses et les itinéraires. Elle reste chiffrée sur ce téléphone et sert uniquement à contacter HeiGIT.")
                TextButton({ uri.openUri("https://openrouteservice.org/sign-up/") }) { Text("Obtenir une clé ↗") }
                OutlinedTextField(value, { value = it.trim() }, Modifier.fillMaxWidth(), enabled = !saving,
                    label = { Text(if (model.configured) "Nouvelle clé" else "Clé API") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (value.isNotEmpty() && !valid) Caption("Colle uniquement la clé, sans espaces.")
                if (error) Text("Impossible de modifier la clé sur ce téléphone.", color = MaterialTheme.colorScheme.error)
                if (model.configured) TextButton({ save("") }, enabled = !saving) { Text("Retirer la clé et effacer le trajet") }
            }
        },
        confirmButton = { Button({ save(value) }, enabled = valid && !saving) { Text("Enregistrer") } },
        dismissButton = { TextButton(close, enabled = !saving) { Text("Annuler") } })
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
                if (results.isEmpty()) feedback = "Aucun résultat. Essaie avec la rue et la commune."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                feedback = routingError(e)
            } finally { busy = false }
        }
    }
    AlertDialog(onDismissRequest = close, title = { Text(if (start) "Départ" else "Arrivée") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it; results = emptyList(); feedback = "" },
                    Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, label = { Text("Adresse ou lieu") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }))
                Button(::search, Modifier.fillMaxWidth(), enabled = !busy && query.trim().length >= 2) {
                    Text(if (busy) "Recherche…" else "Rechercher")
                }
                if (feedback.isNotBlank()) Text(feedback)
                for (p in results) {
                    HorizontalDivider()
                    Text(p.name, Modifier.fillMaxWidth().clickable { choose(p) }.padding(vertical = 10.dp))
                }
                if (results.isEmpty() && !busy) {
                    Caption("Dernier lieu d’Aujourd’hui · approximatif")
                    OutlinedButton({ choose(current) }, Modifier.fillMaxWidth()) { Text(current.name) }
                    Caption("Pour un trajet précis, indique une adresse. HeiGIT reçoit ta recherche et les lieux choisis. Open-Meteo reçoit trois points arrondis.")
                }
            }
        }, confirmButton = { TextButton(close) { Text("Fermer") } })
}
