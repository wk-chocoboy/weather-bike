package fr.bikeweather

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
        prefs.edit().putString("style",next.id).apply()
        avatar = next
    } }
    CompositionLocalProvider(LocalAvatar provides avatar,LocalSave provides save,content=content)
}

@Composable
internal fun AvatarButton(scene: RideScene? = null, modifier: Modifier = Modifier, preview: (@Composable () -> Unit)? = null) {
    val saved = LocalAvatar.current
    val save = LocalSave.current
    var draft by rememberSaveable { mutableStateOf<String?>(null) }
    if (preview == null) TextButton(onClick = { draft = saved.id }) { Text("Mon avatar") }
    else Column(modifier.clickable(onClickLabel = "Modifier mon avatar", role = Role.Button) { draft = saved.id },
        horizontalAlignment = Alignment.End) {
        preview()
        Text("Mon avatar ›", color = Purple, fontSize = 12.sp, lineHeight = 16.sp)
    }
    val a = Avatar.decode(draft ?: return)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Dialog(onDismissRequest={ draft=null }) {
        Surface(shape=MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Text("Mon avatar",style=MaterialTheme.typography.titleLarge)
                AvatarRide(scene ?: demoScene,
                    Modifier.fillMaxWidth().heightIn(max=165.dp).aspectRatio(1.3f),a)
                Options(listOf("Cycliste","Casque","Vélo"),tab) { tab=it }
                key(tab) {
                    Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
                        when (tab) {
                            0 -> {
                                Options(listOf("Femme","Homme"),a.gender) { draft=a.copy(gender=it).id }
                                Swatches("Teinte de peau",skinColors,(1..5).map { "Teinte $it" },a.tone) { draft=a.copy(tone=it).id }
                                Caption("Cheveux")
                                Options(listOf("Queue de cheval","Courts","Carré"),a.cut) { draft=a.copy(cut=it).id }
                                Swatches("Couleur",hairColors,listOf("Brun","Châtain","Blond","Roux","Gris"),a.hair) { draft=a.copy(hair=it).id }
                            }
                            1 -> {
                                Options(listOf("Urbain","Sport"),a.helmet) { draft=a.copy(helmet=it).id }
                                Swatches("Casque",equipmentColors,colors,a.shell) { draft=a.copy(shell=it).id }
                            }
                            else -> {
                                Options(listOf("Ville","Route"),a.bike) { draft=a.copy(bike=it).id }
                                Swatches("Cadre",equipmentColors,colors,a.frame) { draft=a.copy(frame=it).id }
                            }
                        }
                        TextButton(onClick={ draft=Avatar().id }) { Text("Réinitialiser") }
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    TextButton(onClick={draft=null}) { Text("Annuler") }
                    Button(onClick={save(a);draft=null}) { Text("Enregistrer") }
                }
            }
        }
    }
}

internal val demoScene = RideScene(Gear.RAIN,Gear.PANTS,0,0,0)
private val colors = listOf("Violet","Menthe","Corail","Citron","Ivoire","Bleu")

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
    Caption("$label · ${names[index]}")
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
