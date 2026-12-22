package fr.bikeweather

import fr.bikeweather.Gear.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AvatarTest {
    private fun read(name: String) = File("src/main/assets/ride/$name.json").readText()

    @Test fun preferencesRoundTripAndInvalidFallback() {
        val a = Avatar(1,4,2,4,1,5,1,5)
        assertEquals(a,Avatar.decode(a.id))
        assertEquals(Avatar(),Avatar.decode("99999999"))
        assertEquals(Avatar(),Avatar.decode(""))
    }

    @Test fun bothSilhouettesKeepTheChosenHairAndEquipment() {
        val tops = listOf(LIGHT,LONG,WINTER,SHELL,RAIN,ARM)
        val bottoms = listOf(PANTS,SHORTS,LEG,TIGHTS,RAIN_PANTS)
        for (gender in 0..1) for (i in tops.indices) {
            val a = Avatar(gender,i%5,i%3,i%5,i%2,i,i%2,i)
            val scene = RideScene(tops[i],bottoms[i%5],0,0,0)
            val raw = scene.avatarJson(a,::read)
            assertEquals(gender==1,raw.contains("Barbe"))
            assertEquals(a.cut==2,raw.contains("Carré"))
            assertEquals(a.cut==1,raw.contains("Courts"))
            assertEquals(a.bike==1,raw.contains("Cintre"))
            assertEquals(a.helmet==1,raw.contains("Évent"))
            val layers = JSONObject(raw).getJSONArray("layers")
            assertEquals(2,(0 until layers.length()).count { layers.getJSONObject(it).getString("nm").startsWith("Jambe") })
            assertTrue(layers.toString().contains("Décor"))
        }
    }

    @Test fun storyAndAppUseTheSameRider() {
        val a = Avatar(1,3,2,2,1,2,1,1)
        val s = RideScene(RAIN,PANTS,0,0,0)
        val app = s.avatarJson(a,::read)
        val story = s.avatarJson(a) { if (it.contains('_')) "[]" else read(it) }
        assertFalse(JSONObject(story).toString().contains("Décor"))
        assertTrue(app.contains(JSONObject(story).getJSONArray("layers").toString().drop(1).dropLast(1)))
        assertNotEquals(app,s.avatarJson(a.copy(frame=2),::read))
        assertNotEquals(app,s.avatarJson(a.copy(tone=2),::read))
        assertNotEquals(app,s.avatarJson(a.copy(shell=1),::read))
        assertNotEquals(app,s.avatarJson(a.copy(hair=1),::read))
    }

    @Test fun hairAboveArmAndCollarFollowsTorso() {
        for (top in listOf(RAIN,SHELL,WINTER,LONG,LIGHT,ARM)) {
            val raw = read(top.name)
            for (gender in 0..1) for (cut in 0..2) {
                val layers = org.json.JSONArray(Avatar(gender=gender,cut=cut).customize(raw,true))
                val parts = layers.getJSONObject(1).getJSONArray("shapes").getJSONObject(0).getJSONArray("it")
                val arm = layers.getJSONObject(0)
                val shapes = arm.getJSONArray("shapes")
                val hair = shapes.getJSONObject(0)
                assertEquals("Bras et gant",arm.getString("nm"))
                assertEquals("Coiffure",hair.getString("nm"))
                assertEquals(listOf("ponytail","Courts","Carré")[cut],
                    hair.getJSONArray("it").getJSONObject(0).getString("nm"))
                assertEquals(arm.getJSONObject("ks").toString(),layers.getJSONObject(1).getJSONObject("ks").toString())
                assertEquals(parts.getJSONObject(2).toString(),hair.getJSONArray("it").getJSONObject(1).toString())
                assertEquals(if (top==ARM) "LIGHT" else top.name,parts.getJSONObject(0).getString("nm"))
                assertEquals("head_and_helmet",parts.getJSONObject(1).getString("nm"))
            }
        }
    }

    @Test fun sharedRimsForEveryOutfit() {
        for (name in listOf("LEG","PANTS","RAIN_PANTS","SHORTS","TIGHTS")) {
            val raw = read(name)
            val avatar = Avatar()
            val layers = org.json.JSONArray(avatar.customize(raw,false))
            var wheels = 0
            for (i in 0 until layers.length()) {
                val layer = layers.getJSONObject(i)
                if (!layer.getString("nm").startsWith("Roue ")) continue
                val group = layer.getJSONArray("shapes").getJSONObject(0).getJSONArray("it")
                val rim = group.getJSONObject(0).getJSONArray("it")
                assertEquals(85,rim.getJSONObject(1).getJSONObject("o").getInt("k"))
                assertEquals(0.95,rim.getJSONObject(1).getJSONObject("w").getDouble("k"),0.001)
                val spokes = group.getJSONObject(1).getJSONArray("it")
                val outline = spokes.getJSONObject(spokes.length()-2)
                val stroke = spokes.getJSONObject(spokes.length()-3)
                assertEquals("tr",spokes.getJSONObject(spokes.length()-1).getString("ty"))
                assertEquals(1.95,outline.getJSONObject("w").getDouble("k"),0.001)
                assertEquals(82,outline.getJSONObject("o").getInt("k"))
                assertEquals(0.12,outline.getJSONObject("c").getJSONArray("k").getDouble(0),0.001)
                assertEquals(0.94,stroke.getJSONObject("w").getDouble("k"),0.001)
                assertEquals(95,stroke.getJSONObject("o").getInt("k"))
                assertEquals(0.91,stroke.getJSONObject("c").getJSONArray("k").getDouble(0),0.001)
                assertEquals(65,rim.getJSONObject(0).getJSONObject("s").getJSONArray("k").getInt(0))
                wheels++
            }
            assertEquals(2,wheels)
        }
    }
}
