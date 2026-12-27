package fr.bikeweather

import androidx.core.graphics.withTranslation
import androidx.core.graphics.createBitmap
import android.graphics.*
import androidx.core.graphics.PathParser
import androidx.media3.effect.BitmapOverlay
import com.airbnb.lottie.LottieDrawable

// Coordonnées de la maquette 360 × 640, rendues en double résolution.
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class StoryOverlay(
    private val data: Story, private val rider: LottieDrawable, private val photo: Bitmap?,
    private val kit: List<android.graphics.drawable.Drawable>, preview: Boolean, private val compact: Boolean
) : BitmapOverlay() {
    private val image = createBitmap(if (preview) 360 else 720, if (compact) 136 else if (preview) 640 else 1280,Bitmap.Config.ARGB_8888)
    private val c = Canvas(image).apply { if (!preview) scale(2f,2f) }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        textAlign = Paint.Align.CENTER
        strokeCap = Paint.Cap.ROUND
    }
    private val heavy = Typeface.create("sans-serif-black",Typeface.NORMAL)
    private fun path(d: String) = requireNotNull(PathParser.createPathFromPathData(d))
    private val ridge = path("M0 318V258L60 193 81 210 130 154 191 235 220 213 300 267 360 258V318Z")
    private val peak = path("M87 204L130 154 171 209 141 189 146 205 123 180 119 199 113 190Z")
    private val flank = path("M130 154L191 235 220 213 300 267 220 284 151 221 160 219Z")
    private val hill = path("M0 221Q78 227 144 287Q222 275 282 242L360 221V307H0Z")
    private val trees = path("M0 350Q50 330 115 351T275 348L360 350V390H0Z")
    private val pine = path("M-3 0H3V-18L22-14 10-35 17-32 6-54 12-51 0-84-12-51-6-54-17-32-10-35-22-14-3-18Z")
    private val moon = path("M281 164A32 32 0 1 0 304 211A35 35 0 0 1 281 164Z")
    private val water = path("M210 305h105m-74 6h90m-89 6h40m-23 6h57m-110 6h78M25 314h76m-30 12h48")
    private val curve = path("M42 470C89 470 95 444 135 454S177 474 216 461S276 444 318 470")
    private val measure = PathMeasure(curve,false)
    private val progress = Path()
    private val point = FloatArray(2)
    private val bike = path("M-6 3L-3-3H4L0 3H-6M-4-6L0 3M-6-6H-2M6 3L3-6H7")
    private val day = LinearGradient(0f,0f,0f,340f,0xff4551a2.toInt(),0xffffcb9c.toInt(),Shader.TileMode.CLAMP)
    private val night = LinearGradient(0f,0f,0f,340f,0xff0a102c.toInt(),0xff5360a0.toInt(),Shader.TileMode.CLAMP)
    private val shade = LinearGradient(0f,0f,0f,640f,
        intArrayOf(0xf2141435.toInt(),0x95141435.toInt(),0x00141435,0x15141435,0xed161735.toInt(),0xff14132e.toInt()),
        floatArrayOf(0f,.19f,.41f,.59f,.69f,.86f),Shader.TileMode.CLAMP)
    private val stageNames = listOf(labelText(R.string.common_departure),labelText(R.string.common_middle),labelText(R.string.common_arrival))
    private val accent = 0xffffcc72.toInt()
    private val destination = Rect(0,0,360,640)
    private fun text(s: String, y: Int, size: Float, bold: Boolean = false, x: Int = 180,
                     width: Int = 264, color: Int = Color.WHITE) {
        p.typeface = if (bold) heavy else Typeface.DEFAULT
        p.color = color
        p.textSize = size
        val w = p.measureText(s)
        if (w > width) p.textSize *= width / w
        c.drawText(s,x.toFloat(),y.toFloat(),p)
    }
    private fun fill(shape: Path, rgb: Int) {
        p.color = rgb or Color.BLACK
        c.drawPath(shape,p)
    }
    private fun gradient(color: Shader) {
        p.color = Color.WHITE
        p.shader = color
        c.drawRect(0f,0f,360f,640f,p)
        p.shader = null
    }
    private fun tree(x: Float, y: Float, scale: Float) {
        c.withTranslation(x,y) {
            c.scale(scale,scale)
            c.drawPath(pine,p)
        }
    }
    private fun landscape(t: Float, frame: StoryFrame) {
        val dark = frame.night
        gradient(if (dark) night else day)
        if (dark) {
            p.color = 0xbbf6ecff.toInt()
            repeat(52) { c.drawCircle((it*139%360).toFloat(),(it*43%219).toFloat(),.85f,p) }
            fill(moon,0xffedc4)
        } else {
            for (r in 3 downTo 1) {
                p.color = if (r==1) accent else 0x38ffdd96
                c.drawCircle(275f,202f,20f+r*20f,p)
            }
        }
        val cover = frame.scene?.sky ?: 0
        if (cover in 1..4) {
            p.color = if (dark) 0x48586697 else 0x75b2c1dd
            repeat(5) {
                val x = ((it*131+460-t*8)%460)-60
                c.drawOval(x-56,163f+it*10,x+65,182f+it*10,p)
            }
        }
        repeat(2) {
            c.withTranslation(it*360-t*5,0f) {
                fill(ridge,if (dark) 0x333767 else 0x797bb6)
                fill(peak,if (dark) 0x838cc5 else 0xffdfc5)
                fill(flank,0x54569a)
                fill(hill,if (dark) 0x22234c else 0x414c87)
            }
        }
        p.color = if (dark) 0xff344770.toInt() else 0xff83c3cc.toInt()
        c.drawRect(0f,301f,360f,375f,p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = 0x8affe7ce.toInt()
        c.drawPath(water,p)
        p.style = Paint.Style.FILL
        for (i in -1..2) {
            c.withTranslation(i*360-(t*65)%360,0f) {
                fill(trees,if (dark) 0x111931 else 0x20375a)
                tree(30f,350f,1.3f)
                tree(60f,350f,.8f)
                tree(290f,358f,.55f)
                tree(325f,359f,.95f)
            }
        }
        p.color = if (dark) 0xff424366.toInt() else 0xff747095.toInt()
        c.drawRect(0f,380f,360f,640f,p)
        p.strokeWidth = 2f
        p.color = 0xfffdd4ae.toInt()
        c.drawLine(0f,384f,360f,384f,p)
        p.strokeWidth = 4f
        repeat(5) {
            val x = it*130-(t*247)%130
            c.drawLine(x,416f,x+48,416f,p)
        }
        if (cover in 2..4) c.drawColor((cover*25 shl 24) or 0x485577)
    }
    private fun timeline(fraction: Float, stage: Int) {
        p.strokeWidth = 3f
        p.color = 0xff9794bc.toInt()
        p.style = Paint.Style.STROKE
        c.drawPath(curve,p)
        val d = measure.length * fraction
        progress.rewind()
        measure.getSegment(0f,d,progress,true)
        measure.getPosTan(d,point,null)
        p.color = accent
        c.drawPath(progress,p)
        c.withTranslation(point[0],point[1]-5) {
            p.style = Paint.Style.FILL
            c.drawCircle(0f,0f,15f,p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.5f
            p.color = 0xff211633.toInt()
            c.drawCircle(-6f,3f,4f,p)
            c.drawCircle(6f,3f,4f,p)
            c.drawPath(bike,p)
        }
        p.style = Paint.Style.FILL
        data.frames.forEachIndexed { i, _ ->
            val x = 58+122*i
            text(stageNames[i],498,12f,true,x,104,if (i==stage) accent else Color.WHITE)
            text(times[i],516,12f,false,x,105)
        }
    }
    private fun drawKit(y: Int) {
        val half = if (data.trip) 16 else 22
        kit.forEachIndexed { index, icon ->
            val x = 180 + (index * 2 - kit.lastIndex) * 35
            p.color = 0xfff2efff.toInt()
            c.drawRoundRect(x-31f,y-half.toFloat(),x+31f,y+half.toFloat(),9f,9f,p)
            val scale = minOf(58f / icon.intrinsicWidth, (2f * half - 4) / icon.intrinsicHeight)
            val w = (icon.intrinsicWidth * scale / 2).toInt()
            val h = (icon.intrinsicHeight * scale / 2).toInt()
            icon.setBounds(x-w,y-h,x+w,y+h)
            icon.draw(c)
        }
    }

    private val commonUnavailable = labelText(R.string.common_unavailable)
    private val storyReply = labelText(R.string.story_reply)
    private val creditStory = labelText(R.string.credit_story)
    private val creditOsmContributors = labelText(R.string.credit_osm_contributors)
    private val creditWeather = labelText(R.string.credit_weather)
    private val appName = labelText(R.string.app_name)
    private val gloves = data.gear.getOrNull(2)?.label
    private val temperatures = data.frames.mapIndexed { i, frame ->
        labelText(R.string.common_pair, stageNames[i], frame.temperature)
    }
    private val times = data.frames.map { labelText(R.string.common_pair, it.localTime, it.temperature) }
    private val messageTitle = data.message.title

    private val veil = LinearGradient(0f,0f,245f,0f,
        intArrayOf(0xff141432.toInt(),0xd0141432.toInt(),0x00141432),floatArrayOf(0f,.68f,1f),Shader.TileMode.CLAMP)
    private val expand = labelText(R.string.story_expand)
    private val start = labelText(R.string.common_pair,stageNames.first(),data.frames.first().localTime)
    private val summary = labelText(R.string.common_pair,data.frames.first().temperature,data.frames.first().weather)

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val t = (presentationTimeUs % 12_000_000L) / 1000000f
        val fraction = (t / 11.96f).coerceIn(0f,1f)
        val stage = if (compact) 0 else data.stageAt(presentationTimeUs)
        val frame = data.frames[stage]
        if (compact) {
            c.save()
            if (photo != null) c.translate(0f,-252f)
            else {
                c.translate(0f,-82f)
                c.scale(1f,.5f)
            }
        }
        if (photo == null) landscape(t,frame) else {
            p.color = Color.WHITE
            c.drawBitmap(photo,null,destination,p)
        }
        val rain = frame.scene?.rain ?: 0
        if (rain>0 || frame.snow) {
            p.color = 0xaccfe4fa.toInt()
            p.strokeWidth = 1.4f
            repeat(36+rain*20) {
                val x = (it*73+1440-t*94)%374-7
                val y = (it*131+t*(if (frame.snow) 58 else 262))%450-12
                if (frame.snow) c.drawCircle(x,y,1.7f,p) else c.drawLine(x,y,x-5,y+13,p)
            }
        }
        if (compact) {
            c.restore()
            gradient(veil)
            c.save()
            c.translate(170f,-125f)
            c.scale(.6f,.6f)
        } else gradient(shade)
        p.color = 0x60141435
        c.drawOval(62f,402f,300f,416f,p)
        c.withTranslation(48f,207f) {
            rider.setBounds(0,0,264,213)
            rider.progress = Pedaling.phase(presentationTimeUs)
            rider.draw(c)
        }
        if (compact) {
            c.restore()
            p.textAlign = Paint.Align.LEFT
            text(start,28,13f,true,15,168,accent)
            text(messageTitle,57,20f,true,15,178)
            text(summary,83,13f,false,15,178)
            text(expand,118,13f,true,15,168)
            p.textAlign = Paint.Align.CENTER
            return image
        }
        text(data.headline,56,12f,true,color=accent)
        text(messageTitle,85,26f,true,width=246)
        text(data.departure,105,13f,color=0xffe6e5fa.toInt())
        p.color = 0xcc121333.toInt()
        c.drawRoundRect(80f,118f,280f,169f,20f,20f,p)
        text(temperatures[stage],139,14f,true,width=182)
        text(if (frame.scene == null) commonUnavailable else frame.weather,157,12f,width=182)
        if (kit.isNotEmpty()) drawKit(if (data.trip) 192 else 453)
        if (data.trip) {
            text(data.outfit,434,14f,true)
            timeline(fraction,stage)
        } else {
            text(data.outfit,493,16f,true)
            gloves?.let { text(it,513,14f,true) }
        }
        if (data.message == StoryMessage.INVITE) text(storyReply,536,13f,true,color=accent)
        if (data.stamp.isNotEmpty()) text(data.stamp,554,11f,color=accent)
        val muted = 0xffaaaac5.toInt()
        p.textAlign = Paint.Align.LEFT
        if (data.trip) {
            text(creditStory,576,9f,x=15,width=205,color=muted)
            text(creditOsmContributors,589,9f,x=15,width=205,color=muted)
        } else text(creditWeather,588,10f,x=15,width=205,color=muted)
        p.textAlign = Paint.Align.RIGHT
        text(appName,590,17f,true,x=346,width=116)
        p.textAlign = Paint.Align.CENTER
        return image
    }
}
