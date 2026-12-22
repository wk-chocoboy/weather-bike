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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*

@Composable
internal fun StoryButton(zone: ZoneId, create: (Long) -> Story) {
    val context = LocalContext.current
    val avatar = LocalAvatar.current
    var draft by remember { mutableStateOf<Story?>(null) }
    var preview by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf<File?>(null) }
    var taking by remember { mutableStateOf<File?>(null) }
    fun close() {
        draft = null
        preview = false
        capture?.delete()
        capture = null
    }
    fun background(uri: Uri?, file: File? = null) {
        capture?.delete()
        capture = file
        draft = draft?.copy(photo = uri)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) background(uri)
    }
    fun cameraUri(file: File) = FileProvider.getUriForFile(context,context.packageName+".stories",file)
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = taking
        taking = null
        if (success && file != null && file.length() > 0) background(cameraUri(file), file)
        else file?.delete()
    }
    Button(onClick = { draft = create(now()).copy(avatar = avatar) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text("Partager ma sortie →")
    }
    val story = draft ?: return
    if (preview) {
        StoryDialog(story, modify = { preview = false }, close = { close() })
        return
    }
    Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Column(Modifier.safeDrawingPadding().widthIn(max = 520.dp).padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { close() }) { Text("Annuler") }
                    Text("Ma Story", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    AvatarButton(story.frames.first().scene)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    val first = story.frames.first()
                    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = Color(0xfff6f5fb)) {
                        Column(Modifier.padding(14.dp)) {
                            SectionLabel(story.departure)
                            Caption("${first.temperature} · ${first.weather}")
                            if (story.trip) Caption("${story.distance} · Départ, mi-parcours et arrivée")
                            if (story.stamp.isNotEmpty()) Text(story.stamp, color = Color(0xff983b00))
                            TextButton(onClick = { close() }) { Text("Modifier le départ") }
                        }
                    }
                    Text("Quel message partager ?", style = MaterialTheme.typography.titleMedium)
                    StoryMessage.entries.forEach { message ->
                        val selected = story.message == message
                        val icon = when (message) {
                            StoryMessage.RIDE -> R.drawable.bike
                            StoryMessage.INVITE -> R.drawable.route
                            StoryMessage.KIT -> R.drawable.shirt
                        }
                        Surface(shape = MaterialTheme.shapes.large, color = if (selected) Lavender else Color.White,
                            border = BorderStroke(1.dp, if (selected) Purple else Color(0xffdedbe9))) {
                            Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) {
                                draft = story.copy(message = message)
                            }.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(painterResource(icon), null, Modifier.size(24.dp), tint = Purple)
                                Column(Modifier.weight(1f)) {
                                    SectionLabel(message.title)
                                    Caption(message.hint)
                                }
                                RadioButton(selected, onClick = null)
                            }
                        }
                    }
                    Text("Choisis ton fond", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Paysage animé", "Photo personnelle").forEachIndexed { i, label ->
                            val active = (i == 0) == (story.photo == null)
                            OutlinedButton(onClick = {
                                if (i == 0) background(null)
                                else try { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                                catch (_: Exception) { Toast.makeText(context,"Galerie indisponible",Toast.LENGTH_SHORT).show() }
                            }, modifier = Modifier.weight(1f).heightIn(min = 84.dp),
                                shape = MaterialTheme.shapes.large, contentPadding = PaddingValues(6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (active) Lavender else Color.White),
                                border = BorderStroke(1.dp, if (active) Purple else Color(0xffdedbe9))) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (i == 0) Image(painterResource(R.drawable.rain_landscape), null, Modifier.height(38.dp))
                                    else Icon(painterResource(R.drawable.photo), null, Modifier.size(38.dp))
                                    Text(if (i == 1 && active) "Changer la photo" else label)
                                }
                            }
                        }
                    }
                    TextButton(onClick = {
                        try {
                            val dir = File(context.cacheDir,"story-camera").apply { mkdirs() }
                            dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis()-86400000 }?.forEach { it.delete() }
                            val file = File.createTempFile("photo_",".jpg",dir)
                            taking = file
                            camera.launch(cameraUri(file))
                        } catch (_: Exception) {
                            taking?.delete()
                            taking = null
                            Toast.makeText(context,"Appareil photo indisponible",Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Prendre une photo") }
                    Caption("Lieu et coordonnées masqués. Vérifie les visages et les lieux visibles sur la photo recadrée.")
                }
                Button(onClick = {
                    draft = story.copy(avatar = avatar, stamp = forecastStamp(story.updated, now(), zone))
                    preview = true
                },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Voir l’aperçu →") }
                Caption("Story verticale · 12 s · Sans son", Modifier.align(Alignment.CenterHorizontally).padding(6.dp))
            }
        }
    }
}

@Composable
private fun StoryDialog(story: Story, modify: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var video by remember { mutableStateOf<File?>(null) }
    var timing by remember { mutableStateOf("") }
    var percent by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<VideoView?>(null) }
    var paused by remember { mutableStateOf(false) }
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
    Dialog(onDismissRequest = { if (!saving) modify() }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                val file = video
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(enabled = !saving, onClick = modify) { Text("‹ Modifier") }
                    Text("Aperçu",style = MaterialTheme.typography.titleMedium)
                    TextButton(enabled = !saving, onClick = close) { Text("Fermer") }
                }
                if (file == null && error == null) {
                    Text("Création locale… $percent %")
                    LinearProgressIndicator(Modifier.padding(12.dp))
                }
                if (file != null) {
                    Caption(timing)
                    AndroidView(factory = { ctx ->
                        VideoView(ctx).apply {
                            player = this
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
                    Row {
                        TextButton(enabled = reading, onClick = {
                            if (paused) player?.start() else player?.pause()
                            paused = !paused
                        }) { Text(if (paused) "Lire" else "Pause") }
                        TextButton(enabled = reading, onClick = {
                            player?.seekTo(0)
                            player?.start()
                            paused = false
                        }) { Text("Revoir") }
                    }
                    Button(modifier = Modifier.fillMaxWidth(), enabled = reading && !saving, onClick = {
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
                    }) { Text("Partager la Story") }
                    TextButton(enabled = !saving, onClick = {
                        try { save.launch("BikeWeather.mp4") }
                        catch (_: Exception) { error = "Aucun sélecteur de fichiers disponible." }
                    }) { Text(if (saving) "Copie…" else "Enregistrer le MP4") }
                }
                error?.let { Text(it) }
                if (file == null && error == null) TextButton(onClick = modify) { Text("Annuler") }
            }
        }
    }
}
