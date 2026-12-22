package fr.bikeweather

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import java.io.File
import java.time.ZoneId
import kotlinx.coroutines.*

@Composable
internal fun StoryButton(plan: TripPlan, zone: ZoneId, updated: Long, metres: Double) {
    val context = LocalContext.current
    val avatar = LocalAvatar.current
    var choose by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<Story?>(null) }
    var pending by remember { mutableStateOf<Story?>(null) }
    var capture by remember { mutableStateOf<File?>(null) }
    fun resetCapture() {
        capture?.delete()
        capture = null
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            selection = pending?.copy(avatar=avatar,photo = uri)
            choose = false
        }
    }
    fun cameraUri(file: File) = FileProvider.getUriForFile(context,context.packageName+".stories",file)
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = capture
        if (success && file != null && file.length() > 0) {
            selection = pending?.copy(avatar=avatar,photo = cameraUri(file))
            choose = false
        } else resetCapture()
    }
    Button(onClick = {
        pending = plan.story(zone,updated,now(),metres).copy(avatar=avatar)
        choose = true
    }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text("Créer une Story →")
    }
    if (choose) AlertDialog(
        onDismissRequest = { choose = false },
        title = { Text("Ma Story · 12 s") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("La météo et la tenue suivent le trajet choisi. La photo est centrée au format vertical. Vérifie les visages et les lieux visibles avant de partager.")
                AvatarButton(pending?.frames?.firstOrNull()?.scene)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { selection = pending?.copy(avatar=avatar); choose = false },Modifier.fillMaxWidth()) {
                    Text("Paysage animé")
                }
                OutlinedButton(onClick = {
                    try { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    catch (_: Exception) { Toast.makeText(context,"Galerie indisponible",Toast.LENGTH_SHORT).show() }
                },Modifier.fillMaxWidth()) { Text("Choisir une photo") }
                OutlinedButton(onClick = {
                    try {
                        val dir = File(context.cacheDir,"story-camera").apply { mkdirs() }
                        dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis()-86400000 }?.forEach { it.delete() }
                        val file = File.createTempFile("photo_",".jpg",dir)
                        capture = file
                        camera.launch(cameraUri(file))
                    } catch (_: Exception) {
                        resetCapture()
                        Toast.makeText(context,"Appareil photo indisponible",Toast.LENGTH_SHORT).show()
                    }
                },Modifier.fillMaxWidth()) { Text("Prendre une photo") }
            }
        },
        confirmButton = { TextButton(onClick = { choose = false }) { Text("Annuler") } }
    )
    selection?.let { story -> StoryDialog(story) { selection = null; resetCapture() } }
}

@Composable
private fun StoryDialog(story: Story, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var video by remember { mutableStateOf<File?>(null) }
    var timing by remember { mutableStateOf("") }
    var percent by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val file = video
        if (uri != null && file != null) scope.launch {
            saving = true
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri)).use { out ->
                        file.inputStream().use { it.copyTo(out) }
                    }
                }
                Toast.makeText(context,"Vidéo enregistrée",Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "Enregistrement impossible." }
            finally { saving = false }
        }
    }
    LaunchedEffect(story) {
        try { video = exportStory(context,story, { prep, render ->
            timing = String.format(java.util.Locale.FRANCE, "Préparation %.1f s · Vidéo %.1f s",prep/1000.0,render/1000.0)
        }) { percent = it } }
        catch (_: TimeoutCancellationException) { error = "Export trop long. Réessaie." }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "Export impossible. Vérifie l’espace disponible et la compatibilité vidéo." }
    }
    Dialog(onDismissRequest = { if (!saving) close() }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                val file = video
                Text("Ma Story · 12 s",style = MaterialTheme.typography.titleMedium)
                if (file == null && error == null) {
                    Text("Création locale… $percent %")
                    LinearProgressIndicator(Modifier.padding(12.dp))
                }
                if (file != null) {
                    Caption(timing)
                    AndroidView(factory = { ctx ->
                        VideoView(ctx).apply {
                            setOnPreparedListener { it.isLooping = true; start() }
                            setOnInfoListener { _, what, _ ->
                                if (what == android.media.MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) reading = true
                                false
                            }
                            setOnErrorListener { _, _, _ ->
                                reading = false
                                error = "Lecture impossible. Enregistre le MP4 pour le vérifier."
                                true
                            }
                            setVideoURI(Uri.fromFile(file))
                        }
                    }, modifier = Modifier.widthIn(max = 225.dp).fillMaxWidth().aspectRatio(9f/16),
                        onRelease = { it.stopPlayback() })
                    Button(enabled = reading && !saving, onClick = {
                        try {
                            val uri = FileProvider.getUriForFile(context,context.packageName+".stories",file)
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "video/mp4"
                                putExtra(Intent.EXTRA_STREAM,uri)
                                clipData = android.content.ClipData.newRawUri("Story",uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send,"Partager la Story"))
                        } catch (_: Exception) { error = "Partage indisponible. Enregistre la vidéo." }
                    }) { Text("Partager…") }
                    TextButton(enabled = !saving, onClick = {
                        try { save.launch("BikeWeather.mp4") }
                        catch (_: Exception) { error = "Aucun sélecteur de fichiers disponible." }
                    }) { Text(if (saving) "Copie…" else "Enregistrer le MP4") }
                }
                error?.let { Text(it) }
                TextButton(enabled = !saving,onClick = close) { Text(if (file == null && error == null) "Annuler" else "Fermer") }
            }
        }
    }
}
