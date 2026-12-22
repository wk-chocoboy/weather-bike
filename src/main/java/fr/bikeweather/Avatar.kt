package fr.bikeweather

import org.json.JSONArray
import org.json.JSONObject

internal val skinColors = listOf(0xffbd91,0xff966f,0xcd8050,0x985334,0x63342b)
private val shadows = listOf(0xcd8566,0xbc6251,0x9c5036,0x713520,0x43211c)
internal val hairColors = listOf(0x201d39,0x75422c,0xffcf73,0xcf5123,0xbeb9cf)
internal val equipmentColors = listOf(0x8568f5,0x55e1be,0xff744f,0xffe05d,0xfff8e4,0x51b5ff)

internal data class Avatar(
    val gender: Int = 0, val tone: Int = 1, val cut: Int = 0, val hair: Int = 0,
    val helmet: Int = 0, val shell: Int = 0, val bike: Int = 0, val frame: Int = 0
) {
    val id get() = "$gender$tone$cut$hair$helmet$shell$bike$frame"

    companion object {
        fun decode(s: String): Avatar {
            if (!s.matches(Regex("[01][0-4][0-2][0-4][01][0-5][01][0-5]"))) return Avatar()
            val n = s.map { it - '0' }
            return Avatar(n[0],n[1],n[2],n[3],n[4],n[5],n[6],n[7])
        }
    }

    // Les coordonnées suivent le repère des groupes Lottie existants.
    fun customize(raw: String, upper: Boolean): String {
        val layers = JSONArray(raw)
        for (i in 0 until layers.length()) {
            val shapes = layers.getJSONObject(i).getJSONArray("shapes")
            recolor(shapes)
            if (!upper) styleWheel(shapes)
            if (upper && layers.getJSONObject(i).getInt("ind")==2) {
                val parts = shapes.getJSONObject(0).getJSONArray("it")
                val head = parts.named("head_and_helmet").getJSONArray("it")
                val tail = parts.named("ponytail")
                parts.remove(2)
                val hairLayer = when (cut) {
                    0 -> tail
                    1 -> polygon("Courts",hairColors[hair],
                        "126,29 120,36 125,34 124,40 132,35 134,29")
                    else -> polygon("Carré",hairColors[hair],
                        "126,29 121,34 115,38 107,41 119,47 124,42 122,48 130,49 133,39 133,29")
                }
                if (gender == 1) {
                    head.prepend(polygon("Barbe",hairColors[hair],"132,31 141,40 150,38 148,46 141,47 133,39"))
                    val coat = parts.getJSONObject(0).getJSONArray("it")
                    coat.getJSONObject(coat.length()-1).apply {
                        put("a",constant(JSONArray("[104,60]")))
                        put("p",constant(JSONArray("[104,60]")))
                        put("s",constant(JSONArray("[108,110]")))
                    }
                }
                if (helmet == 1) {
                    head.prepend(polygon("Sport",equipmentColors[shell],
                        "126,25 115,18 132,12 145,11 155,17 161,22 148,24"))
                    head.prepend(polygon("Évent",0x262140,"126,17 130,16 137,22 134,22"))
                    head.prepend(polygon("Évent",0x262140,"136,14 140,14 147,20 144,20"))
                }
                // Lottie dessine le premier groupe en dernier. Les cheveux passent
                // devant le bras, mais suivent la rotation du buste et non la manche.
                val torsoMotion = parts.getJSONObject(parts.length()-1)
                val foreground = JSONObject().put("ty","gr").put("nm","Coiffure")
                    .put("it",JSONArray().put(hairLayer).put(torsoMotion))
                layers.getJSONObject(0).getJSONArray("shapes").prepend(foreground)
            }
            if (!upper && layers.getJSONObject(i).getInt("ind")==5 && bike == 1) {
                shapes.named("bag").put("hd",true)
                shapes.named("guards_and_rack").put("hd",true)
                val tubes = shapes.named("frame").getJSONArray("it")
                for (j in 0 until tubes.length()) {
                    val item = tubes.getJSONObject(j)
                    if (item.getString("ty")=="st") item.put("w",constant(4))
                    if (item.getString("ty")=="sh") {
                        val points = item.getJSONObject("ks").getJSONObject("k").getJSONArray("v")
                        for (k in 0 until points.length()) {
                            val v = points.getJSONArray(k)
                            if (v.getInt(0)==87) v.put(0,84).put(1,95)
                            if (v.getInt(0)==169) v.put(0,167).put(1,91)
                        }
                    }
                }
                shapes.prepend(polygon("Cintre",0x171835,
                    "164,76 181,76 187,79 189,85 187,93 182,97 174,97 174,92 181,92 184,89 184,84 180,81 164,81"))
            }
        }
        return layers.toString()
    }

    private fun recolor(items: JSONArray) {
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            item.optJSONArray("it")?.let { recolor(it) }
            val color = item.optJSONObject("c")?.optJSONArray("k") ?: continue
            if (color.length()<3 || !color.optDouble(0).isFinite()) continue
            val rgb = (0..2).fold(0) { acc, j -> (acc shl 8) or (color.getDouble(j)*255+0.5).toInt() }
            val replacement = when (rgb) {
                0xff966f -> skinColors[tone]
                0xbc6251,0xc86756 -> shadows[tone]
                0x211f3a,0x191732 -> hairColors[hair]
                0x6251cc -> equipmentColors[shell]
                0x6853d3 -> if (item.optJSONObject("w")?.optDouble("k")==6.0) equipmentColors[frame] else continue
                else -> continue
            }
            item.put("c",constant(rgba(replacement)))
        }
    }
}

private fun JSONArray.named(name: String) = (0 until length()).map { getJSONObject(it) }.first { it.optString("nm")==name }
private fun JSONArray.prepend(value: JSONObject) {
    for (i in length() downTo 1) put(i,get(i-1))
    put(0,value)
}
private fun constant(value: Any) = JSONObject().put("a",0).put("k",value)
private fun rgba(rgb: Int) = JSONArray(listOf(16,8,0).map { ((rgb shr it) and 255)/255.0 } + 1.0)
private fun polygon(name: String, color: Int, coords: String): JSONObject {
    val points = coords.split(" ")
    val vertices = JSONArray(points.map { JSONArray("[$it]") })
    val tangents = JSONArray(points.map { JSONArray("[0,0]") })
    val shape = JSONObject().put("c",true).put("v",vertices).put("i",tangents).put("o",tangents)
    val path = JSONObject().put("ty","sh").put("ks",constant(shape))
    val fill = JSONObject().put("ty","fl").put("c",constant(rgba(color))).put("o",constant(100)).put("r",1)
    return JSONObject().put("ty","gr").put("nm",name).put("it",JSONArray().put(path).put(fill))
}

// Style commun à toutes les vues, appliqué avant la mise en cache de la composition.
private fun styleWheel(shapes: JSONArray) {
    val group = shapes.optJSONObject(0)?.optJSONArray("it") ?: return
    val spokes = group.optJSONObject(0) ?: return
    if (spokes.optString("nm") !in listOf("front_spokes", "rear_spokes")) return
    val items = spokes.getJSONArray("it")
    val stroke = items.getJSONObject(items.length() - 2)
    // Lottie dessine en ordre inverse. Les deux traits partagent les mêmes tracés et la même rotation.
    val transform = items.getJSONObject(items.length() - 1)
    val outline = JSONObject(stroke.toString()).put("w",constant(1.95)).put("o",constant(82))
        .put("c",constant(JSONArray("[0.12,0.11,0.25,1]")))
    stroke.put("w",constant(0.94)).put("o",constant(95))
        .put("c",constant(JSONArray("[0.91,0.94,1,1]")))
    items.put(items.length() - 1, outline).put(transform)

    // Le liseré partage le pivot des rayons, sous le cadre et la fourche.
    val center = group.getJSONObject(group.length() - 1).getJSONObject("a")
    val circle = JSONObject().put("ty","el").put("d",1).put("p",center)
        .put("s",constant(JSONArray("[65,65]")))
    val line = JSONObject(stroke.toString()).put("w",constant(0.95)).put("o",constant(85))
        .put("c",constant(JSONArray("[0.86,0.91,1,1]")))
    val rim = JSONArray().put(circle).put(line).put(transform)
    group.prepend(JSONObject().put("ty","gr").put("nm","Liseré").put("it",rim))
}

internal fun RideScene.avatarJson(avatar: Avatar, read: (String) -> String) = json { name ->
    val raw = read(name)
    if (name == top.name || name == bottom.name) avatar.customize(raw,name==top.name) else raw
}
