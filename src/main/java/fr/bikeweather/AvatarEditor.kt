package fr.bikeweather

import androidx.core.content.edit
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

internal val LocalAvatar = compositionLocalOf { Avatar() }
private val LocalSave = staticCompositionLocalOf<(Avatar) -> Unit> { {} }

@Composable
internal fun AvatarProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("avatar",0) }
    var avatar by remember { mutableStateOf(Avatar.decode(prefs.getString("style","").orEmpty())) }
    val save: (Avatar) -> Unit = remember(prefs) { { next ->
        prefs.edit { putString("style", next.id) }
        avatar = next
    } }
    CompositionLocalProvider(LocalAvatar provides avatar,LocalSave provides save,content=content)
}

@Composable
internal fun AvatarButton(
    modifier: Modifier = Modifier,
    scene: RideScene? = null,
    @StringRes labelRes: Int = R.string.avatar_link,
    custom: (@Composable () -> Unit)? = null,
    preview: (@Composable () -> Unit)? = null) {
    val saved = LocalAvatar.current
    val save = LocalSave.current
    var draft by rememberSaveable { mutableStateOf<String?>(null) }
    if (custom != null) Box(modifier.clickable(role = Role.Button) { draft = saved.id }) { custom() }
    else if (preview == null) TextButton(onClick = { draft = saved.id }) { Text(stringResource(R.string.avatar_title)) }
    else Column(modifier.clickable(onClickLabel = stringResource(R.string.avatar_edit_action), role = Role.Button) { draft = saved.id },
        horizontalAlignment = Alignment.End) {
        preview()
        Text(stringResource(labelRes), color = Purple, fontSize = 12.sp, lineHeight = 16.sp)
    }
    val a = Avatar.decode(draft ?: return)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Dialog(onDismissRequest={ draft=null }) {
        Surface(shape=MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Text(stringResource(R.string.avatar_title),style=MaterialTheme.typography.titleLarge)
                AvatarRide(scene ?: demoScene,
                    Modifier.fillMaxWidth().heightIn(max=165.dp).aspectRatio(1.3f),a)
                Options(stringArrayResource(R.array.avatar_tabs).toList(),tab) { tab=it }
                key(tab) {
                    Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
                        when (tab) {
                            0 -> {
                                Options(stringArrayResource(R.array.avatar_riders).toList(),a.gender) { draft=a.copy(gender=it).id }
                                Swatches(stringResource(R.string.avatar_skin),skinColors,(1..5).map { stringResource(R.string.avatar_skin_number, it) },a.tone) { draft=a.copy(tone=it).id }
                                Caption(stringResource(R.string.avatar_hair))
                                Options(stringArrayResource(R.array.avatar_haircuts).toList(),a.cut) { draft=a.copy(cut=it).id }
                                Swatches(stringResource(R.string.avatar_color),hairColors,stringArrayResource(R.array.avatar_hair_colors).toList(),a.hair) { draft=a.copy(hair=it).id }
                            }
                            1 -> {
                                Options(stringArrayResource(R.array.avatar_helmets).toList(),a.helmet) { draft=a.copy(helmet=it).id }
                                Swatches(stringResource(R.string.avatar_helmet),equipmentColors,stringArrayResource(R.array.avatar_equipment_colors).toList(),a.shell) { draft=a.copy(shell=it).id }
                            }
                            else -> {
                                Options(stringArrayResource(R.array.avatar_bikes).toList(),a.bike) { draft=a.copy(bike=it).id }
                                Swatches(stringResource(R.string.avatar_frame),equipmentColors,stringArrayResource(R.array.avatar_equipment_colors).toList(),a.frame) { draft=a.copy(frame=it).id }
                            }
                        }
                        TextButton(onClick={ draft=Avatar().id }) { Text(stringResource(R.string.action_reset)) }
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    TextButton(onClick={draft=null}) { Text(stringResource(R.string.action_cancel)) }
                    Button(onClick={save(a);draft=null}) { Text(stringResource(R.string.action_save)) }
                }
            }
        }
    }
}

internal val demoScene = RideScene(Gear.RAIN,Gear.PANTS,0,0,0)

@Composable
private fun Options(labels: List<String>, index: Int, select: (Int)->Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i,label ->
            FilterChip(selected=i==index,onClick={select(i)},label={Text(label,fontSize=13.sp,lineHeight=15.sp)},
                modifier=Modifier.weight(if (label.length>10) 1.5f else 1f))
        }
    }
}

@Composable
private fun Swatches(label: String, palette: List<Int>, names: List<String>, index: Int, select: (Int)->Unit) {
    Caption(stringResource(R.string.common_pair, label, names[index]))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        palette.forEachIndexed { i, rgb ->
            Box(Modifier.size(44.dp).clip(CircleShape).clickable { select(i) }
                .semantics { contentDescription=names[i]; selected=i==index },contentAlignment=Alignment.Center) {
                Box(Modifier.size(36.dp).border(if (index==i) 2.dp else 1.dp,
                    if (index==i) Purple else Color.LightGray,CircleShape).padding(4.dp)
                    .background(Color(rgb or 0xff000000.toInt()),CircleShape))
            }
        }
    }
}
