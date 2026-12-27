package fr.bikeweather

import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.unit.sp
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
internal fun StoryButton(zone: ZoneId, hours: List<Hour>, initial: Hour, modifier: Modifier, compact: Boolean = false, create: (Hour, Long) -> Story?) {
    val context = LocalContext.current
    val avatar = LocalAvatar.current
    var draft by remember { mutableStateOf<Story?>(null) }
    var preview by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf<File?>(null) }
    var taking by remember { mutableStateOf<File?>(null) }
    var slot by remember { mutableStateOf(initial) }
    var changing by remember { mutableStateOf(false) }
    val cache = remember { StoryVideoCache() }
    var revision by remember { mutableIntStateOf(0) }
    fun close() {
        cache.clear()
        draft = null
        preview = false
        capture?.delete()
        capture = null
    }
    fun background(uri: Uri?, file: File? = null) {
        capture?.delete()
        cache.clear()
        revision++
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
    Button(onClick = { slot = initial; draft = create(initial, now()) },
        modifier = modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(4.dp)) {
        Icon(painterResource(R.drawable.ride_share), null, Modifier.size(17.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(if (compact) R.string.share_short else R.string.story_share_ride), fontSize = 12.sp)
    }
    val base = draft ?: return
    val story = remember(base, avatar) { base.copy(avatar = avatar) }
    var photo by remember(revision, story.photo) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(revision, story.photo) {
        val uri = story.photo ?: return@LaunchedEffect
        try { photo = withContext(Dispatchers.IO) { storyPhoto(context, uri) } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            Toast.makeText(context,context.getString(R.string.error_gallery),Toast.LENGTH_SHORT).show()
            background(null)
        }
    }
    val ready = story.photo == null || photo != null
    fun expand() {
        draft = story.copy(stamp = forecastStamp(story.updated, now(), zone))
        preview = true
    }
    if (preview) {
        StoryDialog(story, photo, cache.find(story),
            { cache.store(story, it) }, modify = { preview = false }, close = { close() })
        return
    }
    if (changing && hours.isNotEmpty()) {
        val pager = rememberPagerState(initialPage = hours.indexOf(slot).coerceAtLeast(0)) { hours.size }
        AlertDialog(onDismissRequest = { changing = false },
            title = { Text(stringResource(R.string.story_change_departure), style = MaterialTheme.typography.titleLarge) },
            text = { Column {
                Caption(time(hours[pager.currentPage].time, zone, "dd/MM/yyyy"))
                DeparturePicker(hours, zone, pager) {}
            } },
            confirmButton = { TextButton(enabled = !pager.isScrollInProgress, onClick = {
                val picked = hours[pager.currentPage]
                val next = create(picked, now())
                if (next != null) {
                    slot = picked
                    draft = next.copy(photo = story.photo, message = story.message)
                    changing = false
                } else Toast.makeText(context,context.getString(R.string.error_no_outfit),Toast.LENGTH_SHORT).show()
            }) { Text(stringResource(R.string.action_apply)) } },
            dismissButton = { TextButton(onClick = { changing = false }) { Text(stringResource(R.string.action_cancel)) } })
    }
    val scroll = rememberScrollState()
    val visible by remember { derivedStateOf { scroll.value < 180 * context.resources.displayMetrics.density } }
    Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Column(Modifier.safeDrawingPadding().widthIn(max = 520.dp).padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { close() }) { Text(stringResource(R.string.action_cancel)) }
                    Text(stringResource(R.string.story_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.width(88.dp))
                }
                Column(Modifier.weight(1f).verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    val first = story.frames.first()
                    if (ready) StoryLive(story, photo, true, visible && !changing,
                        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.story_expand)) { expand() })
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (story.stamp.isNotEmpty()) Text(story.stamp, color = Color(0xff983b00))
                    Text(stringResource(R.string.story_choose_message), style = MaterialTheme.typography.titleMedium)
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
                            }.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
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
                    Text(stringResource(R.string.story_choose_background), style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(stringResource(R.string.story_landscape), stringResource(R.string.story_photo)).forEachIndexed { i, label ->
                            val active = (i == 0) == (story.photo == null)
                            OutlinedButton(onClick = {
                                if (i == 0) background(null)
                                else try { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                                catch (_: Exception) { Toast.makeText(context,context.getString(R.string.error_gallery),Toast.LENGTH_SHORT).show() }
                            }, modifier = Modifier.weight(1f).heightIn(min = 84.dp),
                                shape = MaterialTheme.shapes.large, contentPadding = PaddingValues(6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (active) Lavender else Color.White),
                                border = BorderStroke(1.dp, if (active) Purple else Color(0xffdedbe9))) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (i == 0) Image(painterResource(R.drawable.rain_landscape), null, Modifier.height(38.dp))
                                    else Icon(painterResource(R.drawable.photo), null, Modifier.size(38.dp))
                                    Text(if (i == 1 && active) stringResource(R.string.story_change_photo) else label)
                                }
                            }
                        }
                    }
                    TextButton(modifier = Modifier.align(Alignment.CenterHorizontally), onClick = {
                        try {
                            val dir = File(context.cacheDir,"story-camera").apply { mkdirs() }
                            dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis()-86400000 }?.forEach { it.delete() }
                            val file = File.createTempFile("photo_",".jpg",dir)
                            taking = file
                            camera.launch(cameraUri(file))
                        } catch (_: Exception) {
                            taking?.delete()
                            taking = null
                            Toast.makeText(context,context.getString(R.string.error_camera),Toast.LENGTH_SHORT).show()
                        }
                    }) { Text(stringResource(R.string.story_take_photo)) }
                    HorizontalDivider()
                    StorySetting(R.drawable.story_clock, stringResource(R.string.story_change_departure),
                        stringResource(R.string.common_pair, story.departure, first.temperature),
                        Modifier.clickable { changing = true })
                    if (story.trip) Caption(stringResource(R.string.story_stops, story.distance))
                    HorizontalDivider()
                    AvatarButton(Modifier.fillMaxWidth(), first.scene, custom = {
                        val colors = stringArrayResource(R.array.avatar_equipment_colors)
                        StorySetting(R.drawable.bike, stringResource(R.string.story_edit_avatar),
                            stringResource(R.string.story_colors, colors[avatar.shell].lowercase(), colors[avatar.frame].lowercase()))
                    })
                    Caption(stringResource(R.string.story_privacy))
                }
                Button(enabled = ready, onClick = { expand() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.story_preview_action)) }
                Caption(stringResource(R.string.story_format), Modifier.align(Alignment.CenterHorizontally).padding(6.dp))
            }
        }
    }
}

@Composable
private fun StorySetting(icon: Int, title: String, detail: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null,
            Modifier.padding(end = 12.dp).size(24.dp), tint = Purple)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Caption(detail)
        }
        Text(stringResource(R.string.common_chevron), color = Purple, fontSize = 22.sp)
    }
}

@Composable
private fun StoryDialog(story: Story, photo: Bitmap?, cached: File?, onReady: (File) -> Unit,
                        modify: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var video by remember { mutableStateOf(cached) }
    var timing by remember { mutableStateOf("") }
    var percent by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var replay by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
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
                Toast.makeText(context,context.getString(R.string.story_saved),Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = context.getString(R.string.error_save) }
            finally { saving = false }
        }
    }
    fun deliver(share: Boolean) {
        if (exporting || saving) return
        exporting = true
        error = null
        percent = 0
        scope.launch {
            try {
                val file = video?.takeIf { it.length() > 0 } ?: exportStory(context, story, photo, { prep, render ->
                    timing = String.format(uiLocale, context.getString(R.string.story_timings),prep/1000.0,render/1000.0)
                }) { percent = it }.also { video = it; onReady(it) }
                ensureActive()
                if (share) {
                    file.setLastModified(System.currentTimeMillis())
                    val uri = FileProvider.getUriForFile(context,context.packageName+".stories",file)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "video/mp4"
                        putExtra(Intent.EXTRA_STREAM,uri)
                        clipData = android.content.ClipData.newRawUri(context.getString(R.string.story_clip_label),uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send,context.getString(R.string.story_share)))
                } else save.launch("BikeWeather.mp4")
            } catch (_: TimeoutCancellationException) { error = context.getString(R.string.error_timeout) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                error = context.getString(if (video == null) R.string.error_export else if (share) R.string.error_share else R.string.error_files)
            } finally { exporting = false }
        }
    }
    Dialog(onDismissRequest = { if (!saving) modify() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(enabled = !saving, onClick = modify) { Text(stringResource(R.string.story_modify)) }
                    Text(stringResource(R.string.story_preview),style = MaterialTheme.typography.titleLarge)
                    TextButton(enabled = !saving, onClick = close) { Text(stringResource(R.string.action_close)) }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    StoryLive(story, photo, false, !exporting && !saving, Modifier, paused, replay)
                }
                if (exporting) {
                    Text(stringResource(R.string.story_progress, percent))
                    LinearProgressIndicator(Modifier.padding(12.dp))
                    TextButton(onClick = modify) { Text(stringResource(R.string.action_cancel)) }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { paused = !paused }) {
                            Text(stringResource(if (paused) R.string.action_play else R.string.action_pause))
                        }
                        Caption(stringResource(R.string.story_format), Modifier.weight(1f, fill = false))
                        TextButton(onClick = { replay++; paused = false }) { Text(stringResource(R.string.story_replay)) }
                    }
                    if (video != null) Caption(timing.ifEmpty { stringResource(R.string.story_cached) })
                    Button(modifier = Modifier.fillMaxWidth(), enabled = !saving, onClick = { deliver(true) }) {
                        Text(stringResource(R.string.story_share))
                    }
                    TextButton(enabled = !saving, onClick = { deliver(false) }) {
                        Text(stringResource(if (saving) R.string.story_copying else R.string.story_save))
                    }
                }
                error?.let { Text(it) }
            }
        }
    }
}
